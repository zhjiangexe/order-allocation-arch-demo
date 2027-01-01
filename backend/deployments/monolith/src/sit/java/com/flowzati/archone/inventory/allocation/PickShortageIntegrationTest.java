package com.flowzati.archone.inventory.allocation;

import static org.assertj.core.api.Assertions.assertThat;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inventory.allocation.application.invocation.ReportPickShortageCommand;
import com.flowzati.archone.inventory.allocation.application.invocation.ReserveNextStockOperationCommand;
import com.flowzati.archone.inventory.allocation.application.state.ReservationQueueKey;
import com.flowzati.archone.inventory.allocation.application.usecase.ReportPickShortageUsecase;
import com.flowzati.archone.inventory.allocation.application.usecase.ReserveNextStockOperationUsecase;
import com.flowzati.archone.inventory.balance.application.store.StockQuantStore;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.movement.application.enums.StockOperationCancellationStatus;
import com.flowzati.archone.inventory.movement.application.service.StockOperationCancellationService;
import com.flowzati.archone.inventory.movement.domain.enums.PickShortageReason;
import com.flowzati.archone.inventory.position.onhand.testsupport.StockFixtures;
import com.flowzati.archone.ordering.application.store.OrderStore;
import com.flowzati.archone.ordering.domain.aggregate.Order;
import com.flowzati.archone.testsupport.MovementFixtures;
import com.flowzati.archone.testsupport.MovementFixtures.AssignedPickingScenario;
import com.flowzati.archone.testsupport.OrderFixtures;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import com.flowzati.archone.testsupport.SitDatabase;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 揀貨時貨少了，庫存這一側在真的資料庫上：停用那一格、改派別格、等補貨的先後、取消。 */
@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
class PickShortageIntegrationTest {

    private static final String SKU = "SKU-SHORT";
    private static final Instant NOW = PostgreSQLTestConfiguration.NOW;
    /** Linux 的時間有九位小數，存進資料庫後只剩六位。 */
    private static final Instant REPORTED_AT = NOW.plusNanos(338);

    private static final UUID STAFF_ID = IdGenerator.nextId();
    private static final ReservationQueueKey QUEUE =
            new ReservationQueueKey(OrderFixtures.OWNER_ID, OrderFixtures.FACILITY_ID, SKU);

    private final UUID shelfA = IdGenerator.nextId();
    private final UUID shelfB = IdGenerator.nextId();

    @Autowired
    private ReportPickShortageUsecase reportPickShortageUsecase;

    @Autowired
    private ReserveNextStockOperationUsecase reserveNextStockOperationUsecase;

    @Autowired
    private StockOperationCancellationService stockOperationCancellationService;

    @Autowired
    private OrderStore orderStore;

    @Autowired
    private StockQuantStore stockQuantStore;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void seed() {
        OrderFixtures.seedCatalog(jdbcTemplate, OrderFixtures.OWNER_ID, SKU);
        seedLocation(shelfA, "WH-TEST/A");
        seedLocation(shelfB, "WH-TEST/B");
    }

    @AfterEach
    void clearDatabase() {
        SitDatabase.clear(jdbcTemplate);
    }

    @Test
    @DisplayName("別格有貨：缺的改從別格拿，那一格停用等複查；重送同一筆不會再做一次")
    void reassignsTheMissingQuantityToAnotherLocation() {
        UUID atA = stockAt(shelfA, 10);
        AssignedPickingScenario order = assigned(atA, 4, 1);
        UUID atB = stockAt(shelfB, 10);
        ReportPickShortageCommand report = shortage(order, shelfA, 3);

        reportPickShortageUsecase.execute(report);
        reportPickShortageUsecase.execute(report);

        assertThat(reserved(atA)).as("拿到的 1 件仍然占住").isOne();
        assertThat(reserved(atB)).isEqualTo(3);
        assertThat(onHand(atA)).as("系統不自己扣帳").isEqualTo(10);
        assertThat(jdbcTemplate.queryForList(
                        "SELECT location_id FROM stock_recounts WHERE closed_at IS NULL", UUID.class))
                .containsExactly(shelfA);
        assertThat(events())
                .containsExactly("PickShortageReassignedIntegrationEvent:" + report.pickTaskId() + ":" + shelfB + ":3");
        assertThat(jdbcTemplate.queryForList(
                        "SELECT type || ':' || (recorded_by IS NOT NULL) FROM stock_operation_records"
                                + " WHERE stock_operation_id = ? ORDER BY id",
                        String.class,
                        order.stockOperationId()))
                .containsExactly("PICK_SHORTAGE:true", "LOCATIONS_REASSIGNED:false");
    }

    @Test
    @DisplayName("停用的那一格不再配給別張單；補到別格後，先回報缺貨的先補，新訂單排在後面")
    void waitsForReplenishmentInTheOrderShortagesWereReported() {
        UUID atA = stockAt(shelfA, 20);
        AssignedPickingScenario first = assigned(atA, 4, 1);
        AssignedPickingScenario second = assigned(atA, 2, 2);
        ReportPickShortageCommand firstShortage = shortage(first, shelfA, 4);
        ReportPickShortageCommand secondShortage = shortage(second, shelfA, 1);

        reportPickShortageUsecase.execute(firstShortage);
        reportPickShortageUsecase.execute(secondShortage);
        UUID newOrderId = IdGenerator.nextId();
        Order newOrder = OrderFixtures.pendingOrder(newOrderId, SKU, 1, NOW.plusSeconds(3));
        orderStore.save(newOrder);
        MovementFixtures.seedConfirmedPicking(jdbcTemplate, newOrder);

        assertThat(events())
                .as("A 格帳上還有貨，但已經停用")
                .containsExactly(
                        "PickShortageWaitingIntegrationEvent:" + firstShortage.pickTaskId(),
                        "PickShortageWaitingIntegrationEvent:" + secondShortage.pickTaskId());
        assertThat(reserveNext()).isFalse();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM stock_recounts", Integer.class))
                .as("同一格同一個商品只要複查一次")
                .isOne();

        UUID atB = stockAt(shelfB, 3);
        assertThat(reserveNext()).as("3 件不夠第一筆的 4 件，第二筆與新訂單都不能先拿").isFalse();
        jdbcTemplate.update("UPDATE stock_quants SET on_hand_quantity = 5 WHERE id = ?", atB);

        assertThat(reserveNext()).isTrue();
        assertThat(reserved(atB)).isEqualTo(4);
        assertThat(reserveNext()).isTrue();
        assertThat(reserved(atB)).isEqualTo(5);
        assertThat(reserveNext()).as("補完兩筆缺貨就沒有了，新訂單繼續等").isFalse();
        assertThat(MovementFixtures.moveStatesOf(jdbcTemplate, newOrderId)).containsExactly("CONFIRMED");

        jdbcTemplate.update("UPDATE stock_quants SET on_hand_quantity = 6 WHERE id = ?", atB);
        assertThat(reserveNext()).isTrue();
        assertThat(MovementFixtures.moveStatesOf(jdbcTemplate, newOrderId)).containsExactly("RESERVED");
    }

    @Test
    @DisplayName("等補貨的單取消：不再等貨，之後補的貨給別人；取消後才到的回報仍然停用那一格")
    void cancellingStopsWaitingForStock() {
        UUID atA = stockAt(shelfA, 10);
        AssignedPickingScenario waiting = assigned(atA, 4, 1);
        reportPickShortageUsecase.execute(shortage(waiting, shelfA, 4));
        AssignedPickingScenario reportedLate = assigned(atA, 2, 2);

        assertThat(cancel(waiting)).isEqualTo(StockOperationCancellationStatus.CANCELLED);
        assertThat(cancel(reportedLate)).isEqualTo(StockOperationCancellationStatus.CANCELLED);
        reportPickShortageUsecase.execute(shortage(reportedLate, shelfA, 2));
        UUID atB = stockAt(shelfB, 10);

        assertThat(reserveNext()).isFalse();
        assertThat(reserved(atA)).isZero();
        assertThat(reserved(atB)).isZero();
        assertThat(jdbcTemplate.queryForList("SELECT status FROM stock_pick_shortages", String.class))
                .containsExactly("CANCELLED", "CANCELLED");
        assertThat(events())
                .filteredOn(event -> event.startsWith("PickShortage"))
                .hasSize(1);
    }

    private StockOperationCancellationStatus cancel(AssignedPickingScenario order) {
        return new TransactionTemplate(transactionManager)
                .execute(ignored -> stockOperationCancellationService.cancel(order.stockOperationId(), List.of(), NOW));
    }

    private boolean reserveNext() {
        return reserveNextStockOperationUsecase.execute(new ReserveNextStockOperationCommand(QUEUE));
    }

    private AssignedPickingScenario assigned(UUID stockQuantId, int quantity, int sequence) {
        Instant receivedAt = NOW.minusSeconds(60 - sequence);
        Order order = OrderFixtures.allocatedOrder(IdGenerator.nextId(), SKU, quantity, receivedAt, receivedAt);
        orderStore.save(order);
        return MovementFixtures.seedAssignedPicking(jdbcTemplate, order, stockQuantId, quantity);
    }

    private ReportPickShortageCommand shortage(AssignedPickingScenario order, UUID locationId, int quantity) {
        return new ReportPickShortageCommand(
                IdGenerator.nextId(),
                order.stockOperationId(),
                order.movementId(),
                locationId,
                StockFixtures.EXPIRES_ON,
                quantity,
                PickShortageReason.NOT_FOUND,
                REPORTED_AT,
                STAFF_ID);
    }

    private UUID stockAt(UUID locationId, int onHandQuantity) {
        UUID id = IdGenerator.nextId();
        stockQuantStore.save(new StockQuant(
                id,
                OrderFixtures.OWNER_ID,
                locationId,
                SKU,
                StockFixtures.ARRIVED_ON,
                StockFixtures.EXPIRES_ON,
                onHandQuantity,
                0,
                null));
        return id;
    }

    private void seedLocation(UUID id, String code) {
        jdbcTemplate.update(
                "INSERT INTO stock_locations (id, facility_id, code, name, usage) VALUES (?, ?, ?, ?, 'INTERNAL')",
                id,
                OrderFixtures.FACILITY_ID,
                code,
                code);
    }

    private int reserved(UUID stockQuantId) {
        return stockQuantStore.findById(stockQuantId).orElseThrow().getReservedQuantity();
    }

    private int onHand(UUID stockQuantId) {
        return stockQuantStore.findById(stockQuantId).orElseThrow().getOnHandQuantity();
    }

    private List<String> events() {
        return jdbcTemplate.queryForList(
                "SELECT concat_ws(':', type, payload::jsonb ->> 'pickTaskId',"
                        + " payload::jsonb #>> '{picks,0,locationId}', payload::jsonb #>> '{picks,0,quantity}')"
                        + " FROM event_outbox WHERE type LIKE 'PickShortage%' ORDER BY timestamp, id",
                String.class);
    }
}
