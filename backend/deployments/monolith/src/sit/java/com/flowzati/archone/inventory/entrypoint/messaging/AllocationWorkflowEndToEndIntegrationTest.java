package com.flowzati.archone.inventory.entrypoint.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.contracts.inventory.v1.InventoryEventDestinations;
import com.flowzati.archone.contracts.inventory.v1.OrderAllocationCommittedIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservedIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.StockOperationLifecycleIntegrationEvent;
import com.flowzati.archone.contracts.ordering.v1.OrderCancelledIntegrationEvent;
import com.flowzati.archone.contracts.ordering.v1.OrderPlacedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.PutbackConfirmedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentCancelledIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.UnreturnedGoodsReportedIntegrationEvent;
import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.allocation.application.enums.StockAssignmentOutcome;
import com.flowzati.archone.inventory.allocation.application.invocation.AssignStockLocationsCommand;
import com.flowzati.archone.inventory.allocation.application.store.StockReservationBacklogStore;
import com.flowzati.archone.inventory.allocation.application.usecase.AssignStockLocationsUsecase;
import com.flowzati.archone.inventory.allocation.application.usecase.ReserveNextStockOperationUsecase;
import com.flowzati.archone.inventory.allocation.application.usecase.StockOperationBacklogInteractor;
import com.flowzati.archone.inventory.allocation.entrypoint.messaging.AllocationEventSubscriptions;
import com.flowzati.archone.inventory.balance.application.store.StockQuantStore;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.movement.application.invocation.ConfirmStockReceiptCommand;
import com.flowzati.archone.inventory.movement.application.invocation.CountStockCommand;
import com.flowzati.archone.inventory.movement.application.invocation.UnreserveStockOperationCommand;
import com.flowzati.archone.inventory.movement.application.store.StockOperationReconciliationStore;
import com.flowzati.archone.inventory.movement.application.store.StockRecountStore;
import com.flowzati.archone.inventory.movement.application.usecase.ConfirmStockReceiptUsecase;
import com.flowzati.archone.inventory.movement.application.usecase.CountStockUsecase;
import com.flowzati.archone.inventory.movement.application.usecase.UnreserveStockOperationUsecase;
import com.flowzati.archone.inventory.movement.domain.enums.StockCountStatus;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockCount;
import com.flowzati.archone.inventory.movement.entrypoint.messaging.MovementEventSubscriptions;
import com.flowzati.archone.inventory.position.onhand.testsupport.StockFixtures;
import com.flowzati.archone.ordering.application.store.OrderStore;
import com.flowzati.archone.ordering.domain.aggregate.Order;
import com.flowzati.archone.ordering.domain.enums.OrderStatus;
import com.flowzati.archone.ordering.entrypoint.messaging.OrderingEventSubscriptions;
import com.flowzati.archone.testsupport.MovementFixtures;
import com.flowzati.archone.testsupport.OrderFixtures;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import com.flowzati.archone.testsupport.SitDatabase;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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

@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
class AllocationWorkflowEndToEndIntegrationTest {

    @Autowired
    private com.flowzati.archone.testsupport.AllocationOrderLifecycleEventDriver consumer;

    @Autowired
    private ConfirmStockReceiptUsecase confirmStockReceiptUsecase;

    @Autowired
    private com.flowzati.archone.testsupport.AllocationOutcomeDrainFactory outcomeDrainFactory;

    @Autowired
    private com.flowzati.archone.testsupport.InventoryEventDrainFactory inventoryEventDrainFactory;

    @Autowired
    private OrderStore orderStore;

    @Autowired
    private StockQuantStore stockQuantStore;

    @Autowired
    private UnreserveStockOperationUsecase unreserveStockOperationUsecase;

    @Autowired
    private AssignStockLocationsUsecase assignStockLocationsUsecase;

    @Autowired
    private StockReservationBacklogStore reservationBacklogStore;

    @Autowired
    private ReserveNextStockOperationUsecase reserveNextStockOperationUsecase;

    @Autowired
    private CountStockUsecase countStockUsecase;

    @Autowired
    private StockRecountStore stockRecountStore;

    @Autowired
    private StockOperationReconciliationStore stockOperationReconciliationStore;

    @Autowired
    private BusinessClock businessClock;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void clearDatabase() {
        SitDatabase.clear(jdbcTemplate);
    }

    /** 訂單行的 (owner_id, sku_code) 有外鍵指向主檔,寫入訂單前主檔必須先存在。 */
    @BeforeEach
    void seedCatalogForOrders() {
        OrderFixtures.seedCatalog(
                jdbcTemplate,
                OrderFixtures.OWNER_ID,
                "SKU-AVAILABLE",
                "SKU-FIFO",
                "SKU-PARTIALLY-RESERVED",
                "SKU-BASKET-A",
                "SKU-BASKET-B");
    }

    @Test
    @DisplayName("下單整合事件應完成配置、寫入 Inbox 並建立 Outbox")
    void shouldAllocateOrderFromKafkaIntegrationEventAndWriteOutbox() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID stockQuantId = IdGenerator.nextId();
        Instant receivedAt = PostgreSQLTestConfiguration.NOW.minusSeconds(1);
        orderStore.save(OrderFixtures.pendingOrder(orderId, "SKU-AVAILABLE", 3, receivedAt));
        stockQuantStore.save(StockFixtures.unexpiredBatch(stockQuantId, "SKU-AVAILABLE", 10, 0));

        OrderPlacedIntegrationEvent event = new OrderPlacedIntegrationEvent(IdGenerator.nextId(), orderId, receivedAt);
        consumer.consume(event);
        UUID allocationOutcomeEventId = jdbcTemplate.queryForObject(
                "SELECT id FROM event_outbox WHERE type = ? ORDER BY timestamp",
                UUID.class,
                OrderStockReservedIntegrationEvent.EVENT_TYPE);
        assertThat(tableCount("event_outbox")).isOne();

        // 配貨只寫自己的表並發事件；訂單狀態由 ordering 收到那則事件後才推進。SIT 沒有
        // Debezium，所以這裡自己把 outbox 的配貨結果餵回去——production 裡是 Kafka 做這件事。
        //
        // 這一步不只是為了讓斷言通過：它同時驗證 ordering 的 consumer 真的消費得了那些事件。
        assertThat(outcomeDrain().drain()).isPositive();

        assertThat(inboxClaimExists(AllocationEventSubscriptions.ORDER_PLACEMENT, event.getEventId()))
                .isTrue();
        assertThat(inboxClaimExists(OrderingEventSubscriptions.ALLOCATION_RESULTS, allocationOutcomeEventId))
                .isTrue();

        // 重新投遞同一則 outcome 時仍會走完整 typed chain，但 Inbox 會在 handler 前擋掉重複效果。
        assertThat(outcomeDrain().drain()).isPositive();
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM event_inbox WHERE subscriber_id = ? AND event_id = ?",
                        Integer.class,
                        OrderingEventSubscriptions.ALLOCATION_RESULTS,
                        allocationOutcomeEventId))
                .isOne();
        assertThat(orderStore.findById(orderId))
                .hasValueSatisfying(order -> assertThat(order.getStatus()).isEqualTo(OrderStatus.ALLOCATED));
        // 收單時只答應數量，還沒決定從哪個儲位拿。
        assertThat(MovementFixtures.moveStatesOf(jdbcTemplate, orderId)).containsExactly("RESERVED");
        assertThat(heldBy(orderId)).isEmpty();
        assertThat(stockQuantStore.findById(stockQuantId))
                .hasValueSatisfying(
                        pool -> assertThat(pool.getReservedQuantity()).isZero());

        assignLocations(orderId);

        assertThat(stockQuantStore.findById(stockQuantId))
                .hasValueSatisfying(
                        pool -> assertThat(pool.getReservedQuantity()).isEqualTo(3));
        assertThat(heldBy(orderId)).singleElement().satisfies(held -> {
            assertThat(held.stockQuantId()).isEqualTo(stockQuantId);
            assertThat(held.quantity()).isEqualTo(3);
        });
        assertThat(MovementFixtures.moveStatesOf(jdbcTemplate, orderId)).containsExactly("ASSIGNED");
        Map<String, Object> outbox = jdbcTemplate.queryForMap(
                "SELECT type, route, aggregateid FROM event_outbox WHERE type = ?",
                OrderAllocationCommittedIntegrationEvent.EVENT_TYPE);
        assertThat(outbox)
                .containsEntry("type", OrderAllocationCommittedIntegrationEvent.EVENT_TYPE)
                .containsEntry("route", InventoryEventDestinations.ALLOCATION_EVENTS)
                .containsEntry("aggregateid", orderId.toString());
    }

    @Test
    @DisplayName("儲位已指定的單取消：等倉庫回報後放開沒揀的，已揀的占住到放回儲位為止")
    void shouldHoldPickedStockUntilItIsPutBack() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID stockQuantId = IdGenerator.nextId();
        Instant reservedAt = PostgreSQLTestConfiguration.NOW.minusSeconds(1);
        Order order = OrderFixtures.allocatedOrder(
                orderId, "SKU-PARTIALLY-RESERVED", 4, reservedAt.minusSeconds(1), reservedAt);
        orderStore.save(order);
        stockQuantStore.save(StockFixtures.unexpiredBatch(stockQuantId, "SKU-PARTIALLY-RESERVED", 10, 0));
        var scenario = MovementFixtures.seedAssignedPicking(jdbcTemplate, order, stockQuantId, 4);

        OrderCancelledIntegrationEvent orderCancelled =
                new OrderCancelledIntegrationEvent(IdGenerator.nextId(), orderId, PostgreSQLTestConfiguration.NOW);
        consumer.consume(orderCancelled);

        assertThat(inboxClaimExists(MovementEventSubscriptions.ORDER_CANCELLATIONS, orderCancelled.getEventId()))
                .isTrue();
        assertThat(MovementFixtures.moveStatesOf(jdbcTemplate, orderId))
                .as("倉庫還沒回報，不知道哪些貨已經被拿走")
                .containsExactly("ASSIGNED");
        assertStock(stockQuantId, 10, 4);

        UUID pickTaskId = IdGenerator.nextId();
        UUID shipmentId = IdGenerator.nextId();
        ShipmentCancelledIntegrationEvent shipmentCancelled = new ShipmentCancelledIntegrationEvent(
                IdGenerator.nextId(),
                shipmentId,
                scenario.stockOperationId(),
                orderId,
                IdGenerator.nextId(),
                PostgreSQLTestConfiguration.NOW,
                "客戶取消",
                PostgreSQLTestConfiguration.NOW,
                List.of(new ShipmentCancelledIntegrationEvent.PickedGoods(
                        pickTaskId,
                        scenario.movementId(),
                        OrderFixtures.LOCATION_ID,
                        stockQuantStore.findById(stockQuantId).orElseThrow().getExpiryDate(),
                        3)));
        consumer.consume(shipmentCancelled);
        // 確認訊息遺失而重送同一則事件，結果不變。
        consumer.consume(shipmentCancelled);

        assertStock(stockQuantId, 10, 3);
        assertThat(heldBy(orderId)).isEmpty();
        assertThat(MovementFixtures.moveStatesOf(jdbcTemplate, orderId)).containsExactly("CANCELLED");
        assertThat(jdbcTemplate.queryForMap("""
                        SELECT route, aggregateid,
                               payload::jsonb ->> 'action' AS action,
                               payload::jsonb #>> '{moves,0,batches,0,stockQuantId}' AS stock_quant_id,
                               payload::jsonb #>> '{moves,0,batches,0,quantity}' AS quantity
                          FROM event_outbox
                         WHERE type = ?
                        """, StockOperationLifecycleIntegrationEvent.EVENT_TYPE))
                .containsEntry("route", InventoryEventDestinations.STOCK_OPERATION_EVENTS)
                .containsEntry("aggregateid", scenario.stockOperationId().toString())
                .containsEntry("action", "CANCELLED")
                .containsEntry("stock_quant_id", stockQuantId.toString())
                .containsEntry("quantity", "4");

        UUID otherLocationId = IdGenerator.nextId();
        jdbcTemplate.update(
                "INSERT INTO stock_locations (id, facility_id, code, name, usage) VALUES (?, ?, 'WH-TEST/B', '另一格', 'INTERNAL')",
                otherLocationId,
                OrderFixtures.FACILITY_ID);
        UUID staffId = IdGenerator.nextId();
        PutbackConfirmedIntegrationEvent original = putback(
                shipmentId, scenario.stockOperationId(), orderId, pickTaskId, OrderFixtures.LOCATION_ID, 2, staffId);
        consumer.consume(original);
        consumer.consume(original);
        assertStock(stockQuantId, 10, 1);

        PutbackConfirmedIntegrationEvent elsewhere =
                putback(shipmentId, scenario.stockOperationId(), orderId, pickTaskId, otherLocationId, 1, staffId);
        consumer.consume(elsewhere);

        assertStock(stockQuantId, 9, 0);
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT on_hand_quantity FROM stock_quants WHERE location_id = ?",
                        Integer.class,
                        otherLocationId))
                .isOne();
        assertThat(jdbcTemplate.queryForList(
                        "SELECT type FROM stock_operation_records WHERE stock_operation_id = ? ORDER BY id",
                        String.class,
                        scenario.stockOperationId()))
                .containsExactly("UNRESERVED", "HELD_FOR_PUTBACK", "PUT_BACK", "PUT_BACK");
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM stock_operation_records WHERE type = 'PUT_BACK' AND recorded_by = ?",
                        Integer.class,
                        staffId))
                .as("每一次放回都記下是誰")
                .isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM stock_records WHERE type = 'PUT_BACK' AND recorded_by = ?",
                        Integer.class,
                        staffId))
                .as("只有放到別的儲位才改變每一格的現有數量")
                .isOne();
    }

    @Test
    @DisplayName("取消後找不到或放不回去：不再占住但停用那一格，等確認的結果要重數，數過才更正庫存")
    void shouldRecountPickedStockThatWasNotReturned() {
        UUID orderId = IdGenerator.nextId();
        UUID stockQuantId = IdGenerator.nextId();
        Instant reservedAt = PostgreSQLTestConfiguration.NOW.minusSeconds(1);
        Order order = OrderFixtures.allocatedOrder(
                orderId, "SKU-PARTIALLY-RESERVED", 3, reservedAt.minusSeconds(1), reservedAt);
        orderStore.save(order);
        stockQuantStore.save(StockFixtures.unexpiredBatch(stockQuantId, "SKU-PARTIALLY-RESERVED", 10, 0));
        LocalDate expiryDate =
                stockQuantStore.findById(stockQuantId).orElseThrow().getExpiryDate();
        UUID adjustmentLocationId = IdGenerator.nextId();
        jdbcTemplate.update(
                "INSERT INTO stock_locations (id, facility_id, code, name, usage) VALUES (?, NULL, 'FIXTURE/Inventory', '盤點調整', 'INVENTORY')",
                adjustmentLocationId);
        var scenario = MovementFixtures.seedAssignedPicking(jdbcTemplate, order, stockQuantId, 3);
        UUID shipmentId = IdGenerator.nextId();
        UUID pickTaskId = IdGenerator.nextId();
        UUID staffId = IdGenerator.nextId();
        consumer.consume(new ShipmentCancelledIntegrationEvent(
                IdGenerator.nextId(),
                shipmentId,
                scenario.stockOperationId(),
                orderId,
                IdGenerator.nextId(),
                PostgreSQLTestConfiguration.NOW,
                "客戶取消",
                PostgreSQLTestConfiguration.NOW,
                List.of(new ShipmentCancelledIntegrationEvent.PickedGoods(
                        pickTaskId, scenario.movementId(), OrderFixtures.LOCATION_ID, expiryDate, 3))));

        UnreturnedGoodsReportedIntegrationEvent missing =
                unreturned(shipmentId, scenario.stockOperationId(), orderId, pickTaskId, "找不到", staffId);
        consumer.consume(missing);
        consumer.consume(missing);

        assertStock(stockQuantId, 10, 2);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM allocatable_stock_quants", Integer.class))
                .as("停用後那一格都不能賣，帳上也還沒扣")
                .isZero();
        UUID recountId = jdbcTemplate.queryForObject("SELECT id FROM stock_recounts", UUID.class);
        UUID firstCountId = IdGenerator.nextId();
        // 架上應該有 8 件：另外 2 件還等著放回。
        assertThat(count(recountId, firstCountId, expiryDate, 1).status())
                .isEqualTo(StockCountStatus.AWAITING_CONFIRMATION);

        consumer.consume(unreturned(shipmentId, scenario.stockOperationId(), orderId, pickTaskId, "罐子凹了", staffId));
        consumer.consume(putback(
                shipmentId, scenario.stockOperationId(), orderId, pickTaskId, OrderFixtures.LOCATION_ID, 1, staffId));

        assertStock(stockQuantId, 10, 0);
        assertThat(stockRecountStore.findCount(firstCountId)).hasValueSatisfying(count -> {
            assertThat(count.status()).isEqualTo(StockCountStatus.REJECTED);
            assertThat(count.decidedBy()).as("系統退回的，沒有操作的人").isNull();
        });
        assertThat(jdbcTemplate.queryForList(
                        "SELECT cause || ':' || quantity || ':' || reason FROM stock_recount_reports WHERE reported_by = ? ORDER BY id",
                        String.class,
                        staffId))
                .containsExactly("UNRETURNED:1:找不到", "UNRETURNED:1:罐子凹了");
        assertThat(jdbcTemplate.queryForList(
                        "SELECT type FROM stock_operation_records WHERE stock_operation_id = ? ORDER BY id",
                        String.class,
                        scenario.stockOperationId()))
                .containsExactly("HELD_FOR_PUTBACK", "UNRETURNED", "UNRETURNED", "PUT_BACK");

        assertThat(count(recountId, IdGenerator.nextId(), expiryDate, 8).status())
                .as("只少了沒放回的 2 件")
                .isEqualTo(StockCountStatus.APPLIED);
        assertStock(stockQuantId, 8, 0);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM allocatable_stock_quants", Integer.class))
                .isOne();
        assertThat(stockOperationReconciliationStore.inspect(1).healthy()).isTrue();
    }

    private StockCount count(UUID recountId, UUID countId, LocalDate expiryDate, int goodQuantity) {
        String shelfVersion = stockRecountStore
                .findShelfStock(OrderFixtures.OWNER_ID, OrderFixtures.LOCATION_ID, "SKU-PARTIALLY-RESERVED")
                .version();
        return countStockUsecase.count(new CountStockCommand(
                countId,
                recountId,
                AccessibleOwners.all(),
                null,
                shelfVersion,
                List.of(new CountStockCommand.Counted(expiryDate, goodQuantity, 0)),
                null,
                PostgreSQLTestConfiguration.NOW));
    }

    private static UnreturnedGoodsReportedIntegrationEvent unreturned(
            UUID shipmentId, UUID stockOperationId, UUID orderId, UUID pickTaskId, String reason, UUID staffId) {
        return new UnreturnedGoodsReportedIntegrationEvent(
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                shipmentId,
                stockOperationId,
                orderId,
                pickTaskId,
                1,
                reason,
                PostgreSQLTestConfiguration.NOW,
                staffId);
    }

    private void assertStock(UUID stockQuantId, int onHand, int reserved) {
        assertThat(stockQuantStore.findById(stockQuantId)).hasValueSatisfying(quant -> {
            assertThat(quant.getOnHandQuantity()).isEqualTo(onHand);
            assertThat(quant.getReservedQuantity()).isEqualTo(reserved);
        });
    }

    private static PutbackConfirmedIntegrationEvent putback(
            UUID shipmentId,
            UUID stockOperationId,
            UUID orderId,
            UUID pickTaskId,
            UUID locationId,
            int quantity,
            UUID staffId) {
        return new PutbackConfirmedIntegrationEvent(
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                shipmentId,
                stockOperationId,
                orderId,
                pickTaskId,
                locationId,
                quantity,
                PostgreSQLTestConfiguration.NOW,
                staffId);
    }

    @Test
    @DisplayName("unreserved operation 保留相同 move identity，並可重新指派")
    void shouldReallocationCommitterAfterExplicitUnreserve() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID stockQuantId = IdGenerator.nextId();
        Instant receivedAt = PostgreSQLTestConfiguration.NOW.minusSeconds(2);
        orderStore.save(OrderFixtures.pendingOrder(orderId, "SKU-AVAILABLE", 3, receivedAt));
        stockQuantStore.save(StockFixtures.unexpiredBatch(stockQuantId, "SKU-AVAILABLE", 10, 0));

        consumer.consume(new OrderPlacedIntegrationEvent(IdGenerator.nextId(), orderId, receivedAt));
        UUID stockOperationId = jdbcTemplate.queryForObject(
                "SELECT id FROM stock_operations WHERE source_type = 'ORDER' AND source_id = ?",
                UUID.class,
                orderId.toString());
        UUID moveId = jdbcTemplate.queryForObject(
                "SELECT id FROM stock_moves WHERE stock_operation_id = ?", UUID.class, stockOperationId);
        assignLocations(orderId);

        assertThat(unreserveStockOperationUsecase.execute(
                        new UnreserveStockOperationCommand(stockOperationId, PostgreSQLTestConfiguration.NOW)))
                .isTrue();
        assertThat(stockQuantStore.findById(stockQuantId))
                .hasValueSatisfying(
                        quant -> assertThat(quant.getReservedQuantity()).isZero());
        assertThat(jdbcTemplate.queryForMap("""
                        SELECT payload::jsonb ->> 'action' AS action,
                               payload::jsonb #>> '{moves,0,batches,0,stockQuantId}' AS stock_quant_id,
                               payload::jsonb #>> '{moves,0,batches,0,quantity}' AS quantity
                          FROM event_outbox
                         WHERE type = ?
                        """, StockOperationLifecycleIntegrationEvent.EVENT_TYPE))
                .containsEntry("action", "RELEASED")
                .containsEntry("stock_quant_id", stockQuantId.toString())
                .containsEntry("quantity", "3");

        consumer.consume(new OrderPlacedIntegrationEvent(IdGenerator.nextId(), orderId, receivedAt));
        assignLocations(orderId);

        assertThat(stockQuantStore.findById(stockQuantId))
                .hasValueSatisfying(
                        quant -> assertThat(quant.getReservedQuantity()).isEqualTo(3));
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT state FROM stock_operations WHERE id = ?", String.class, stockOperationId))
                .isEqualTo("ASSIGNED");
        assertThat(jdbcTemplate.queryForObject("SELECT state FROM stock_moves WHERE id = ?", String.class, moveId))
                .isEqualTo("ASSIGNED");
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM stock_move_lines WHERE move_id = ?", Integer.class, moveId))
                .isOne();
    }

    @Test
    @DisplayName("同步收貨應只按嚴格 FIFO 配置可完整滿足的前段訂單")
    void shouldAllocateOnlyFifoPrefixAfterReceipt() throws Exception {
        UUID stockQuantId = IdGenerator.nextId();
        UUID firstOrderId = IdGenerator.nextId();
        UUID secondOrderId = IdGenerator.nextId();
        Instant firstBackorderedAt = PostgreSQLTestConfiguration.NOW.minusSeconds(4);
        Instant secondBackorderedAt = firstBackorderedAt.plusSeconds(1);
        stockQuantStore.save(StockFixtures.unexpiredBatch(stockQuantId, "SKU-FIFO", 0, 0));
        MovementFixtures.saveConfirmedPickingOrder(
                orderStore, jdbcTemplate, backorderedOrder(firstOrderId, "SKU-FIFO", 3, firstBackorderedAt));
        MovementFixtures.saveConfirmedPickingOrder(
                orderStore, jdbcTemplate, backorderedOrder(secondOrderId, "SKU-FIFO", 3, secondBackorderedAt));

        receive("SKU-FIFO", 5);
        outcomeDrain().drain();

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM stock_receipt_requests", Integer.class))
                .isEqualTo(1);
        assignLocations(firstOrderId);

        assertThat(orderStore.findById(firstOrderId))
                .hasValueSatisfying(order -> assertThat(order.getStatus()).isEqualTo(OrderStatus.ALLOCATED));
        assertThat(orderStore.findById(secondOrderId))
                .hasValueSatisfying(order -> assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING));
        assertThat(stockQuantStore.findById(stockQuantId)).hasValueSatisfying(pool -> {
            assertThat(pool.getOnHandQuantity()).isEqualTo(5);
            assertThat(pool.getReservedQuantity()).isEqualTo(3);
        });
        assertThat(heldBy(firstOrderId)).isNotEmpty();
        assertThat(heldBy(secondOrderId)).isEmpty();
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM event_outbox WHERE type = ?",
                        Integer.class,
                        OrderStockReservedIntegrationEvent.EVENT_TYPE))
                .isOne();
    }

    @Test
    @DisplayName("取消的單不得被補貨喚醒，貨要落到它後面那張活著的單上")
    void shouldNotWakeACancelledOrderAndShouldGiveTheStockToTheNextLiveOne() throws Exception {
        // **這條守的是行為，不是某個查詢的謂詞。** 取消的單不再是需求，補貨因此看不見它——
        // 而驗證它的方式是「貨去了哪裡」，那個問題不管待配需求是由 view 推導、還是由搬運的
        // 狀態回答，都問得出來。
        //
        // 兩張單刻意都缺同一個 SKU、取消的那張排在前面、補的量只夠一張：
        // 若取消沒有被排除，FIFO 會讓已取消的那張先配到，活著的那張就拿不到貨——**兩個斷言
        // 會同時翻面**，而不是只有一個。
        UUID stockQuantId = IdGenerator.nextId();
        UUID cancelledOrderId = IdGenerator.nextId();
        UUID liveOrderId = IdGenerator.nextId();
        Instant earlier = PostgreSQLTestConfiguration.NOW.minusSeconds(4);

        stockQuantStore.save(StockFixtures.unexpiredBatch(stockQuantId, "SKU-FIFO", 0, 0));

        // **取消的那張要走完整條路：先排進佇列，再讓取消事件把它的搬運取消。**
        //
        // 這一段在這個 change 裡變重了。舊模型下佇列是 demand_lines，它讀 orders.cancelled_at，
        // 所以「訂單被標成取消」本身就足以讓它離開佇列；只存一張 CANCELLED 的訂單就測得到。
        // 現在佇列讀的是搬運，而取消是**由取消事件把搬運轉成 CANCELLED**——不送那則事件，這張
        // 單就只是一張沒有搬運的單，不在佇列裡的理由與「被排除」無關，這條測試會變成恆真。
        // 先取消再一次寫入：訂單只存一次（第二次 save 會撞主鍵，聚合根的 version 不會自己回填）。
        // 最終狀態與「先排隊、後取消」完全相同——搬運存在、訂單已取消、取消事件尚未被消費。
        Order cancelled = backorderedOrder(cancelledOrderId, "SKU-FIFO", 3, earlier);
        cancelled.cancel(
                IdGenerator.nextId(), PostgreSQLTestConfiguration.NOW.minusSeconds(2), "Integration test cancellation");
        MovementFixtures.saveConfirmedPickingOrder(orderStore, jdbcTemplate, cancelled);
        consumer.consume(new OrderCancelledIntegrationEvent(
                IdGenerator.nextId(), cancelledOrderId, PostgreSQLTestConfiguration.NOW.minusSeconds(2)));

        MovementFixtures.saveConfirmedPickingOrder(
                orderStore, jdbcTemplate, backorderedOrder(liveOrderId, "SKU-FIFO", 3, earlier.plusSeconds(1)));

        receive("SKU-FIFO", 3);
        outcomeDrain().drain();

        assignLocations(liveOrderId);

        assertThat(orderStore.findById(cancelledOrderId))
                .hasValueSatisfying(order -> assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED));
        assertThat(heldBy(cancelledOrderId)).isEmpty();

        assertThat(orderStore.findById(liveOrderId))
                .hasValueSatisfying(order -> assertThat(order.getStatus()).isEqualTo(OrderStatus.ALLOCATED));
        assertThat(heldBy(liveOrderId)).isNotEmpty();

        assertThat(stockQuantStore.findById(stockQuantId))
                .hasValueSatisfying(
                        pool -> assertThat(pool.getReservedQuantity()).isEqualTo(3));
    }

    @Test
    @DisplayName("跨兩個 SKU 的單只要一個不足就整張掛帳，另一個 SKU 的庫存一件都不得被預留")
    void shouldReserveNothingWhenOneSkuOfAMultiSkuOrderFallsShort() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID plentifulId = IdGenerator.nextId();
        UUID scarceId = IdGenerator.nextId();
        Instant receivedAt = PostgreSQLTestConfiguration.NOW.minusSeconds(1);
        orderStore.save(OrderFixtures.pendingMultiSkuOrder(
                orderId,
                receivedAt,
                new java.util.LinkedHashMap<>(java.util.Map.of("SKU-BASKET-A", 10, "SKU-BASKET-B", 5))));
        stockQuantStore.save(StockFixtures.unexpiredBatch(plentifulId, "SKU-BASKET-A", 100, 0));
        stockQuantStore.save(StockFixtures.unexpiredBatch(scarceId, "SKU-BASKET-B", 3, 0));

        OrderPlacedIntegrationEvent event = new OrderPlacedIntegrationEvent(IdGenerator.nextId(), orderId, receivedAt);
        consumer.consume(event);
        outcomeDrain().drain();

        // 「有貨卻不配」正是 ship-complete 的內容：為一張出不去的單鎖住 A 的 10 件，只會讓後面
        // 一張本來出得了的單拿不到。整籃原子性必須在真實的資料庫路徑上成立，不只在領域測試裡。
        assertThat(orderStore.findById(orderId))
                .hasValueSatisfying(order -> assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING));
        assertThat(heldBy(orderId)).isEmpty();
        assertThat(stockQuantStore.findById(plentifulId))
                .hasValueSatisfying(
                        pool -> assertThat(pool.getReservedQuantity()).isZero());
        assertThat(stockQuantStore.findById(scarceId))
                .hasValueSatisfying(
                        pool -> assertThat(pool.getReservedQuantity()).isZero());
    }

    @Test
    @DisplayName("跨兩個 SKU 的單在兩者都足夠時整張配到，兩條行各有自己的預留")
    void shouldAllocateTheWholeBasketWhenEverySkuIsCovered() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID firstPoolId = IdGenerator.nextId();
        UUID secondPoolId = IdGenerator.nextId();
        Instant receivedAt = PostgreSQLTestConfiguration.NOW.minusSeconds(1);
        orderStore.save(OrderFixtures.pendingMultiSkuOrder(
                orderId,
                receivedAt,
                new java.util.LinkedHashMap<>(java.util.Map.of("SKU-BASKET-A", 10, "SKU-BASKET-B", 5))));
        stockQuantStore.save(StockFixtures.unexpiredBatch(firstPoolId, "SKU-BASKET-A", 100, 0));
        stockQuantStore.save(StockFixtures.unexpiredBatch(secondPoolId, "SKU-BASKET-B", 100, 0));

        OrderPlacedIntegrationEvent event = new OrderPlacedIntegrationEvent(IdGenerator.nextId(), orderId, receivedAt);
        consumer.consume(event);
        assertThat(outcomeDrain().drain()).isPositive();
        assignLocations(orderId);

        assertThat(orderStore.findById(orderId))
                .hasValueSatisfying(order -> assertThat(order.getStatus()).isEqualTo(OrderStatus.ALLOCATED));
        // 預留的粒度是行 × 批：兩條行各自有一筆，摺成一筆就丟掉了出貨時要的「哪一批為哪一行鎖」。
        assertThat(heldBy(orderId)).hasSize(2);
        assertThat(stockQuantStore.findById(firstPoolId))
                .hasValueSatisfying(
                        pool -> assertThat(pool.getReservedQuantity()).isEqualTo(10));
        assertThat(stockQuantStore.findById(secondPoolId))
                .hasValueSatisfying(
                        pool -> assertThat(pool.getReservedQuantity()).isEqualTo(5));
    }

    @Test
    @DisplayName("同一張單同一個 SKU 的兩行應以加總配一次，不得扣兩次")
    void shouldCountTwoLinesOfTheSameSkuOnceAsTheirSum() throws Exception {
        UUID orderId = IdGenerator.nextId();
        UUID poolId = IdGenerator.nextId();
        Instant receivedAt = PostgreSQLTestConfiguration.NOW.minusSeconds(1);
        Order order = Order.rehydrate(
                orderId,
                OrderFixtures.OWNER_ID,
                "EXT-" + orderId,
                OrderFixtures.deliveryTerms(),
                java.util.List.of(
                        com.flowzati.archone.ordering.domain.entity.OrderLine.create(
                                IdGenerator.nextId(), 1, OrderFixtures.OWNER_ID, "SKU-BASKET-A", 4, null),
                        com.flowzati.archone.ordering.domain.entity.OrderLine.create(
                                IdGenerator.nextId(), 2, OrderFixtures.OWNER_ID, "SKU-BASKET-A", 6, null)),
                OrderStatus.PENDING,
                receivedAt,
                null,
                null,
                null,
                null,
                null);
        orderStore.save(order);
        stockQuantStore.save(StockFixtures.unexpiredBatch(poolId, "SKU-BASKET-A", 10, 0));

        OrderPlacedIntegrationEvent event = new OrderPlacedIntegrationEvent(IdGenerator.nextId(), orderId, receivedAt);
        consumer.consume(event);
        assertThat(outcomeDrain().drain()).isPositive();
        assignLocations(orderId);

        // roadmap 曾記載一支缺 DISTINCT 的佇列查詢，會讓同一張單出現兩次而扣兩次量。取代它的
        // 兩段式查詢在結構上排除了這件事——但那是副作用而非目標，所以要有一支測試明確守著。
        assertThat(orderStore.findById(orderId))
                .hasValueSatisfying(
                        allocated -> assertThat(allocated.getStatus()).isEqualTo(OrderStatus.ALLOCATED));
        assertThat(stockQuantStore.findById(poolId))
                .hasValueSatisfying(
                        pool -> assertThat(pool.getReservedQuantity()).isEqualTo(10));
        assertThat(heldBy(orderId)).hasSize(2);
    }

    @Test
    @DisplayName("補 A 之後，缺 B 的隊首仍不配，且 A 一件都不得被預留")
    void shouldJudgeACandidatesOtherSkuAgainstItsOwnStock() throws Exception {
        UUID poolId = IdGenerator.nextId();
        UUID orderId = IdGenerator.nextId();
        Instant backorderedAt = PostgreSQLTestConfiguration.NOW.minusSeconds(4);
        stockQuantStore.save(StockFixtures.unexpiredBatch(poolId, "SKU-BASKET-A", 0, 0));
        Order order = OrderFixtures.pendingMultiSkuOrder(
                orderId,
                backorderedAt.minusSeconds(1),
                new java.util.LinkedHashMap<>(java.util.Map.of("SKU-BASKET-A", 1, "SKU-BASKET-B", 1)));
        MovementFixtures.saveConfirmedPickingOrder(orderStore, jdbcTemplate, order);

        receive("SKU-BASKET-A", 5);
        outcomeDrain().drain();

        // 喚醒是由 A 觸發的，但候選單還要 B——而 B 一批都沒有。只看被補的那個 SKU 的實作會在
        // 這裡把整張單配掉。
        assertThat(orderStore.findById(orderId))
                .hasValueSatisfying(woken -> assertThat(woken.getStatus()).isEqualTo(OrderStatus.PENDING));
        assertThat(heldBy(orderId)).isEmpty();
        assertThat(stockQuantStore.findById(poolId)).hasValueSatisfying(pool -> {
            assertThat(pool.getOnHandQuantity()).isEqualTo(5);
            assertThat(pool.getReservedQuantity()).isZero();
        });
    }

    private Order backorderedOrder(UUID orderId, String sku, int quantity, Instant backorderedAt) {
        return OrderFixtures.backorderedOrder(orderId, sku, quantity, backorderedAt.minusSeconds(1), backorderedAt);
    }

    @Test
    @DisplayName("取消還沒指定儲位的單，下一次巡檢就把數量讓給等貨的單")
    void shouldGiveReservedQuantityToTheNextOrderAfterCancellation() throws Exception {
        UUID firstOrderId = IdGenerator.nextId();
        UUID secondOrderId = IdGenerator.nextId();
        Instant receivedAt = PostgreSQLTestConfiguration.NOW.minusSeconds(4);
        stockQuantStore.save(StockFixtures.unexpiredBatch(IdGenerator.nextId(), "SKU-FIFO", 3, 0));
        for (UUID orderId : java.util.List.of(firstOrderId, secondOrderId)) {
            orderStore.save(OrderFixtures.pendingOrder(orderId, "SKU-FIFO", 3, receivedAt));
            consumer.consume(new OrderPlacedIntegrationEvent(IdGenerator.nextId(), orderId, receivedAt));
        }
        assertThat(MovementFixtures.moveStatesOf(jdbcTemplate, firstOrderId)).containsExactly("RESERVED");
        assertThat(MovementFixtures.moveStatesOf(jdbcTemplate, secondOrderId)).containsExactly("CONFIRMED");

        consumer.consume(new OrderCancelledIntegrationEvent(
                IdGenerator.nextId(), firstOrderId, PostgreSQLTestConfiguration.NOW));
        new StockOperationBacklogInteractor(reservationBacklogStore, reserveNextStockOperationUsecase, businessClock)
                .execute();

        assertThat(MovementFixtures.moveStatesOf(jdbcTemplate, firstOrderId)).containsExactly("CANCELLED");
        assertThat(MovementFixtures.moveStatesOf(jdbcTemplate, secondOrderId)).containsExactly("RESERVED");
    }

    @Test
    @DisplayName("要求剩 30 天的單等新鮮的貨，不擋後面收得下舊貨的單；各拿各的")
    void shouldGiveEachOrderOnlyStockThatIsFreshEnough() throws Exception {
        LocalDate today = LocalDate.parse("2026-08-27");
        UUID strictOrderId = IdGenerator.nextId();
        UUID looseOrderId = IdGenerator.nextId();
        Instant receivedAt = PostgreSQLTestConfiguration.NOW.minusSeconds(4);
        StockQuant soon = StockFixtures.batchExpiringOn("SKU-FIFO", today.plusDays(29), 5, 0);
        stockQuantStore.save(soon);
        place(strictOrderId, 3, 30, receivedAt);
        place(looseOrderId, 3, 0, receivedAt.plusSeconds(1));

        assertThat(MovementFixtures.moveStatesOf(jdbcTemplate, strictOrderId)).containsExactly("CONFIRMED");
        assertThat(MovementFixtures.moveStatesOf(jdbcTemplate, looseOrderId)).containsExactly("RESERVED");

        StockQuant fresh = StockFixtures.batchExpiringOn("SKU-FIFO", today.plusDays(30), 3, 0);
        stockQuantStore.save(fresh);
        new StockOperationBacklogInteractor(reservationBacklogStore, reserveNextStockOperationUsecase, businessClock)
                .execute();
        assertThat(MovementFixtures.moveStatesOf(jdbcTemplate, strictOrderId)).containsExactly("RESERVED");

        assignLocations(strictOrderId);
        assignLocations(looseOrderId);
        assertStock(soon.getId(), 5, 3);
        assertStock(fresh.getId(), 3, 3);
    }

    private void place(UUID orderId, int quantity, int minRemainingDays, Instant receivedAt) {
        orderStore.save(Order.rehydrate(
                orderId,
                OrderFixtures.OWNER_ID,
                "EXT-" + orderId,
                OrderFixtures.deliveryTerms(),
                java.util.List.of(com.flowzati.archone.ordering.domain.entity.OrderLine.create(
                        IdGenerator.nextId(), 1, OrderFixtures.OWNER_ID, "SKU-FIFO", quantity, minRemainingDays)),
                OrderStatus.PENDING,
                receivedAt,
                null,
                null,
                null,
                null,
                null));
        consumer.consume(new OrderPlacedIntegrationEvent(IdGenerator.nextId(), orderId, receivedAt));
    }

    /** 出貨單放行後，庫存才決定從哪些儲位拿。 */
    private void assignLocations(UUID orderId) {
        assertThat(assignStockLocationsUsecase
                        .execute(new AssignStockLocationsCommand(
                                MovementFixtures.stockOperationIdOf(jdbcTemplate, orderId), null))
                        .outcome())
                .isEqualTo(StockAssignmentOutcome.ASSIGNED);
    }

    private void receive(String sku, int quantity) {
        confirmStockReceiptUsecase.execute(new ConfirmStockReceiptCommand(
                IdGenerator.nextId(),
                OrderFixtures.OWNER_ID,
                OrderFixtures.FACILITY_ID,
                OrderFixtures.LOCATION_ID,
                sku,
                StockFixtures.ARRIVED_ON,
                StockFixtures.EXPIRES_ON,
                quantity,
                null,
                null));
        inventoryEventDrainFactory.create().drain();
    }

    /**
     * 這張單目前鎖住了哪些量。
     *
     * <p>路徑是 demand → movement target → 明細，與 {@code CancelMovementsUsecase} 走同一條。回的是清單
     * 而不是單筆：一條行跨三批就有三條明細。
     */
    private java.util.List<MovementFixtures.HeldQuantity> heldBy(java.util.UUID orderId) {
        return MovementFixtures.heldBy(jdbcTemplate, orderId);
    }

    private com.flowzati.archone.testsupport.AllocationOutcomeDrain outcomeDrain() {
        return outcomeDrainFactory.create();
    }

    private boolean inboxClaimExists(String subscriberId, UUID eventId) {
        return jdbcTemplate.queryForObject("""
        SELECT COUNT(*) FROM event_inbox
         WHERE subscriber_id = ? AND event_id = ?
        """, Integer.class, subscriberId, eventId) == 1;
    }

    private int tableCount(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
