package com.flowzati.archone.inbound;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.contracts.inbound.v1.InboundEventDestinations;
import com.flowzati.archone.contracts.inventory.v1.InventoryEventDestinations;
import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.ApplicationRuleViolationException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inbound.application.enums.InboundApplicationErrorCode;
import com.flowzati.archone.inbound.application.invocation.CompleteInspectionCommand;
import com.flowzati.archone.inbound.application.invocation.ConfirmArrivalCommand;
import com.flowzati.archone.inbound.application.invocation.ConfirmPutawayCommand;
import com.flowzati.archone.inbound.application.invocation.CreateInboundOrderCommand;
import com.flowzati.archone.inbound.application.invocation.MarkPutawayStockedCommand;
import com.flowzati.archone.inbound.application.invocation.RetryStockUpdateCommand;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import com.flowzati.archone.inbound.application.usecase.CompleteInspectionUsecase;
import com.flowzati.archone.inbound.application.usecase.ConfirmArrivalUsecase;
import com.flowzati.archone.inbound.application.usecase.ConfirmPutawayUsecase;
import com.flowzati.archone.inbound.application.usecase.CreateInboundOrderUsecase;
import com.flowzati.archone.inbound.application.usecase.MarkOverduePutawaysInteractor;
import com.flowzati.archone.inbound.application.usecase.MarkPutawayStockedUsecase;
import com.flowzati.archone.inbound.application.usecase.ResendPendingPutawaysInteractor;
import com.flowzati.archone.inbound.application.usecase.RetryStockUpdateUsecase;
import com.flowzati.archone.inbound.domain.enums.InboundOrderStatus;
import com.flowzati.archone.inbound.domain.enums.PutawayStatus;
import com.flowzati.archone.inbound.domain.valueobject.ArrivalLine;
import com.flowzati.archone.inbound.domain.valueobject.InboundOrderLine;
import com.flowzati.archone.inbound.entrypoint.messaging.InboundEventSubscriptions;
import com.flowzati.archone.inventory.allocation.application.store.StockAllocationSupplyStore;
import com.flowzati.archone.inventory.balance.application.store.StockRecordStore;
import com.flowzati.archone.inventory.balance.domain.enums.StockRecordType;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockRecord;
import com.flowzati.archone.inventory.movement.application.usecase.ConfirmStockReceiptUsecase;
import com.flowzati.archone.inventory.movement.entrypoint.messaging.MovementEventSubscriptions;
import com.flowzati.archone.messaging.kafka.KafkaMessageMapper;
import com.flowzati.archone.messaging.testsupport.ControllableMessageConsumerImplementation;
import com.flowzati.archone.testsupport.OrderFixtures;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import com.flowzati.archone.testsupport.SitDatabase;
import com.flowzati.archone.testsupport.StockReceiptFixture;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/** Events 模式：上架 → 增加庫存 → 標示已入庫存，以及庫存沒有增加時的重送、期限與重試。 */
@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
@DisplayName("上架後增加庫存")
class InboundStockUpdateIntegrationTest {

    private static final AccessibleOwners ALL = AccessibleOwners.all();
    private static final UUID OPERATOR = UUID.fromString("00000000-0000-0000-0000-0000000000f7");
    private static final LocalDate IN_DATE = LocalDate.of(2026, 8, 27);
    private static final LocalDate EXPIRY_DATE = LocalDate.of(2027, 8, 27);

    @Autowired
    private CreateInboundOrderUsecase createInboundOrderUsecase;

    @Autowired
    private ConfirmArrivalUsecase confirmArrivalUsecase;

    @Autowired
    private CompleteInspectionUsecase completeInspectionUsecase;

    @Autowired
    private ConfirmPutawayUsecase confirmPutawayUsecase;

    @Autowired
    private MarkPutawayStockedUsecase markPutawayStockedUsecase;

    @Autowired
    private RetryStockUpdateUsecase retryStockUpdateUsecase;

    @Autowired
    private ResendPendingPutawaysInteractor resendPendingPutawaysInteractor;

    @Autowired
    private MarkOverduePutawaysInteractor markOverduePutawaysInteractor;

    @Autowired
    private ConfirmStockReceiptUsecase confirmStockReceiptUsecase;

    @Autowired
    private StockRecordStore stockRecordStore;

    @Autowired
    private StockAllocationSupplyStore stockAllocationSupplyStore;

    @Autowired
    private InboundOrderStore inboundOrderStore;

    @Autowired
    private ControllableMessageConsumerImplementation transport;

    @Autowired
    private KafkaMessageMapper messageMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final UUID order = IdGenerator.nextId();
    private final UUID truck = IdGenerator.nextId();

    @BeforeEach
    void setUp() {
        OrderFixtures.seedCatalog(jdbcTemplate, OrderFixtures.OWNER_ID, "SKU-1");
        createInboundOrderUsecase.create(new CreateInboundOrderCommand(
                order,
                OrderFixtures.OWNER_ID,
                OrderFixtures.FACILITY_ID,
                "PO-1",
                IN_DATE,
                List.of(new InboundOrderLine("SKU-1", 100)),
                null,
                false,
                null));
        confirmArrivalUsecase.confirm(new ConfirmArrivalCommand(order, truck, ALL, null));
        completeInspectionUsecase.complete(new CompleteInspectionCommand(
                order, truck, ALL, null, List.of(new ArrivalLine("SKU-1", 98, 2)), false));
    }

    @AfterEach
    void clearDatabase() {
        SitDatabase.clear(jdbcTemplate);
    }

    @Test
    @DisplayName("每上架一批就增加庫存，全部入庫存後才是已入庫；重複送達不會多加")
    void increasesStockPerPutaway() {
        UUID first = putAway(60);
        assertThat(onHand()).isZero();
        assertThat(deliverPutaways()).isOne();
        assertThat(onHand()).isEqualTo(60);
        assertThat(status(first)).isEqualTo(PutawayStatus.STOCK_UPDATING);
        assertThat(deliverReceipts()).isOne();
        assertThat(status(first)).isEqualTo(PutawayStatus.STOCKED);
        assertThat(orderStatus()).isEqualTo(InboundOrderStatus.RECEIVING);

        UUID second = putAway(38);
        waited(second, Duration.ofMinutes(10));
        resendPendingPutawaysInteractor.execute();
        assertThat(deliverPutaways()).isEqualTo(2);
        assertThat(deliverReceipts()).isEqualTo(2);

        assertThat(onHand()).isEqualTo(98);
        assertThat(orderStatus()).isEqualTo(InboundOrderStatus.COMPLETED);
    }

    @Test
    @DisplayName("沒有效期的商品不填效期就能上架，同一天的併成一批，而且可以配給訂單")
    void stocksProductsWithoutExpiryDate() {
        jdbcTemplate.update("UPDATE products SET has_expiry_date = FALSE");

        assertThatThrownBy(() -> putAway(IdGenerator.nextId(), 60, EXPIRY_DATE))
                .isInstanceOfSatisfying(
                        ApplicationRuleViolationException.class,
                        rejected -> assertThat(rejected.errorCode())
                                .isEqualTo(InboundApplicationErrorCode.EXPIRY_DATE_MISMATCH));
        UUID first = IdGenerator.nextId();
        putAway(first, 60, null);
        putAway(first, 60, null);
        putAway(IdGenerator.nextId(), 38, null);
        assertThat(deliverPutaways()).isEqualTo(2);
        deliverReceipts();

        assertThat(orderStatus()).isEqualTo(InboundOrderStatus.COMPLETED);
        assertThat(stockAllocationSupplyStore
                        .findBySku(OrderFixtures.OWNER_ID, OrderFixtures.FACILITY_ID, List.of("SKU-1"), IN_DATE)
                        .forSku("SKU-1"))
                .singleElement()
                .satisfies(supply -> {
                    assertThat(supply.expiryDate()).isNull();
                    assertThat(supply.availableToPromise()).isEqualTo(98);
                });
    }

    @Test
    @DisplayName("有效期的商品沒有填效期時不能上架")
    void requiresExpiryDate() {
        assertThatThrownBy(() -> putAway(IdGenerator.nextId(), 60, null))
                .isInstanceOf(ApplicationRuleViolationException.class);
        assertThat(published()).isZero();
    }

    @Test
    @DisplayName("庫存異動紀錄記得是哪張入庫單、誰上架、改前與改後；重複送達只記一次")
    void recordsWhoIncreasedStock() {
        UUID first = putAway(60);
        UUID second = putAway(38);
        waited(first, Duration.ofMinutes(10));
        resendPendingPutawaysInteractor.execute();
        deliverPutaways();

        List<StockRecord> stockRecords = stockRecordStore.findRecent(ALL, OrderFixtures.FACILITY_ID, 10);

        assertThat(stockRecords).extracting(StockRecord::referenceId).containsExactly(second, first);
        assertThat(stockRecords).allSatisfy(stockRecord -> {
            assertThat(stockRecord.type()).isEqualTo(StockRecordType.RECEIVED);
            assertThat(stockRecord.inboundOrderId()).isEqualTo(order);
            assertThat(stockRecord.userId()).isEqualTo(OPERATOR);
        });
        assertThat(stockRecords.getFirst().changes()).singleElement().satisfies(change -> {
            assertThat(change.onHandBefore()).isEqualTo(60);
            assertThat(change.onHandAfter()).isEqualTo(98);
        });
    }

    @Test
    @DisplayName("同一次上架送出兩次只發布一次")
    void publishesARepeatedRequestOnce() {
        UUID putaway = IdGenerator.nextId();
        putAway(putaway, 60);
        putAway(putaway, 60);

        assertThat(published()).isOne();
    }

    @Test
    @DisplayName("滿 10 分鐘才重新發布；滿 30 分鐘標示需要處理並停止發布；重試後補上庫存")
    void resendsThenMarksAndRetries() {
        UUID putaway = putAway(98);
        waited(putaway, Duration.ofMinutes(10).minusSeconds(1));
        checkStockUpdates();
        assertThat(published()).isOne();

        waited(putaway, Duration.ofMinutes(10));
        checkStockUpdates();
        assertThat(published()).isEqualTo(2);
        assertThat(status(putaway)).isEqualTo(PutawayStatus.STOCK_UPDATING);

        waited(putaway, Duration.ofMinutes(30));
        checkStockUpdates();
        checkStockUpdates();
        assertThat(published()).isEqualTo(2);
        assertThat(status(putaway)).isEqualTo(PutawayStatus.NEEDS_ATTENTION);

        retry(putaway);
        retry(putaway);
        checkStockUpdates();
        assertThat(published()).isEqualTo(3);
        assertThat(status(putaway)).isEqualTo(PutawayStatus.STOCK_UPDATING);

        deliverPutaways();
        deliverReceipts();
        assertThat(onHand()).isEqualTo(98);
        assertThat(orderStatus()).isEqualTo(InboundOrderStatus.COMPLETED);
        retry(putaway);
        assertThat(published()).isEqualTo(3);
    }

    @Test
    @DisplayName("標示需要處理後才增加庫存，仍會變成已入庫存")
    void acceptsLateStock() {
        UUID putaway = putAway(98);
        waited(putaway, Duration.ofMinutes(30));
        checkStockUpdates();
        assertThat(status(putaway)).isEqualTo(PutawayStatus.NEEDS_ATTENTION);

        deliverPutaways();
        deliverReceipts();

        assertThat(orderStatus()).isEqualTo(InboundOrderStatus.COMPLETED);
    }

    @Test
    @DisplayName("直接收貨的回報不是上架紀錄，略過且不影響入庫單")
    void ignoresDirectReceipts() {
        UUID putaway = putAway(98);
        StockReceiptFixture.confirm(confirmStockReceiptUsecase, "SKU-1", 5);

        assertThat(deliverReceipts()).isOne();

        assertThat(status(putaway)).isEqualTo(PutawayStatus.STOCK_UPDATING);
    }

    @Test
    @DisplayName("同一張單的多筆結果同時送達時，每一筆都會標示，不會互相覆蓋")
    void keepsEveryConcurrentResult() throws Exception {
        List<UUID> putaways = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            putaways.add(putAway(14));
        }
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newFixedThreadPool(putaways.size())) {
            List<Future<?>> results = new ArrayList<>();
            for (UUID putaway : putaways) {
                results.add(executor.submit(() -> {
                    start.await();
                    markPutawayStockedUsecase.mark(new MarkPutawayStockedCommand(putaway));
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> result : results) {
                result.get();
            }
        }

        assertThat(orderStatus()).isEqualTo(InboundOrderStatus.COMPLETED);
    }

    private UUID putAway(int quantity) {
        UUID putaway = IdGenerator.nextId();
        putAway(putaway, quantity);
        return putaway;
    }

    private void putAway(UUID putaway, int quantity) {
        putAway(putaway, quantity, EXPIRY_DATE);
    }

    private void putAway(UUID putaway, int quantity, LocalDate expiryDate) {
        confirmPutawayUsecase.confirm(new ConfirmPutawayCommand(
                order,
                truck,
                ALL,
                OPERATOR,
                putaway,
                "SKU-1",
                OrderFixtures.LOCATION_ID,
                IN_DATE,
                expiryDate,
                quantity,
                null));
    }

    private void retry(UUID putaway) {
        retryStockUpdateUsecase.retry(new RetryStockUpdateCommand(order, truck, ALL, null, putaway));
    }

    private void checkStockUpdates() {
        markOverduePutawaysInteractor.execute();
        resendPendingPutawaysInteractor.execute();
    }

    /** 測試時鐘固定，因此改變開始等待的時間。 */
    private void waited(UUID putaway, Duration duration) {
        jdbcTemplate.update(
                "UPDATE inbound_putaways SET stock_update_started_at = ? WHERE id = ?",
                Timestamp.from(PostgreSQLTestConfiguration.NOW.minus(duration)),
                putaway);
    }

    private PutawayStatus status(UUID putaway) {
        return inboundOrderStore
                .findById(order)
                .orElseThrow()
                .putaway(putaway)
                .orElseThrow()
                .status();
    }

    private InboundOrderStatus orderStatus() {
        return inboundOrderStore.findById(order).orElseThrow().status();
    }

    private int onHand() {
        return jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(on_hand_quantity), 0) FROM stock_quants", Integer.class);
    }

    private int published() {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM event_outbox WHERE route = ?",
                Integer.class,
                InboundEventDestinations.PUTAWAY_EVENTS);
    }

    private int deliverPutaways() {
        return deliver(InboundEventDestinations.PUTAWAY_EVENTS, MovementEventSubscriptions.PUTAWAYS);
    }

    private int deliverReceipts() {
        return deliver(
                InventoryEventDestinations.STOCK_RECEIPT_EVENTS, InboundEventSubscriptions.STOCK_RECEIPT_RESULTS);
    }

    /** SIT 沒有 Kafka，把還沒處理的 outbox 訊息直接交給指定的接收端。 */
    private int deliver(String route, String subscriberId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT o.id, o.type, o.partition_key, o.payload, o.headers FROM event_outbox o
                 WHERE o.route = ?
                   AND NOT EXISTS (SELECT 1 FROM event_inbox i WHERE i.subscriber_id = ? AND i.event_id = o.id)
                 ORDER BY o.timestamp, o.id
                """, route, subscriberId);
        for (Map<String, Object> row : rows) {
            ConsumerRecord<String, String> record = new ConsumerRecord<>(
                    route,
                    0,
                    0,
                    row.get("partition_key").toString(),
                    row.get("payload").toString());
            addHeader(record, KafkaMessageMapper.LEGACY_ID_HEADER, row.get("id"));
            addHeader(record, KafkaMessageMapper.LEGACY_EVENT_TYPE_HEADER, row.get("type"));
            addHeader(record, KafkaMessageMapper.SERIALIZED_HEADERS, row.get("headers"));
            transport.emit(subscriberId, route, messageMapper.map(record), 1);
        }
        return rows.size();
    }

    private static void addHeader(ConsumerRecord<String, String> record, String name, Object value) {
        record.headers().add(name, value.toString().getBytes(StandardCharsets.UTF_8));
    }
}
