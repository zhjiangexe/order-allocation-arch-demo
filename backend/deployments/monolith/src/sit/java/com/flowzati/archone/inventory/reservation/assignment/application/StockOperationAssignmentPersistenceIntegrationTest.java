package com.flowzati.archone.inventory.reservation.assignment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.flowzati.archone.contracts.inventory.v1.OrderAllocationCommittedIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservationLostIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservedIntegrationEvent;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.allocation.application.enums.StockAssignmentOutcome;
import com.flowzati.archone.inventory.allocation.application.result.StockOperationAssignmentResult;
import com.flowzati.archone.inventory.allocation.application.service.StockAssignmentService;
import com.flowzati.archone.inventory.allocation.application.service.StockReservationService;
import com.flowzati.archone.inventory.allocation.application.store.OwnerAllocationPolicyStore;
import com.flowzati.archone.inventory.allocation.application.usecase.ReservedStockCheckInteractor;
import com.flowzati.archone.inventory.allocation.application.usecase.ReturnShortReservationUsecase;
import com.flowzati.archone.inventory.allocation.domain.enums.AllocationSequencePolicy;
import com.flowzati.archone.inventory.allocation.domain.service.ShipCompleteFefoStockAllocationPlanner;
import com.flowzati.archone.inventory.allocation.infrastructure.messaging.StockOperationAssignedIntegrationEventAdapter;
import com.flowzati.archone.inventory.allocation.infrastructure.messaging.StockReservationLostIntegrationEventAdapter;
import com.flowzati.archone.inventory.allocation.infrastructure.messaging.StockReservedIntegrationEventAdapter;
import com.flowzati.archone.inventory.allocation.infrastructure.persistence.jdbc.store.MixedExpiryLocationStoreAdapter;
import com.flowzati.archone.inventory.allocation.infrastructure.persistence.jdbc.store.OwnerAllocationPolicyStoreAdapter;
import com.flowzati.archone.inventory.allocation.infrastructure.persistence.jdbc.store.StockAllocationSupplyStoreAdapter;
import com.flowzati.archone.inventory.allocation.infrastructure.persistence.jdbc.store.StockReservationCandidateStoreAdapter;
import com.flowzati.archone.inventory.allocation.planning.testsupport.StockOperationDemandFactory;
import com.flowzati.archone.inventory.balance.infrastructure.persistence.jdbc.store.StockRecordStoreAdapter;
import com.flowzati.archone.inventory.balance.infrastructure.persistence.jpa.repository.JpaStockQuantRepository;
import com.flowzati.archone.inventory.balance.infrastructure.persistence.jpa.store.StockQuantStoreAdapter;
import com.flowzati.archone.inventory.movement.application.invocation.CompleteOutboundMovementsCommand;
import com.flowzati.archone.inventory.movement.application.invocation.UnreserveStockOperationCommand;
import com.flowzati.archone.inventory.movement.application.result.CommittableStockView;
import com.flowzati.archone.inventory.movement.application.service.StockOperationUnreserveService;
import com.flowzati.archone.inventory.movement.application.store.CommittableStockStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationStore;
import com.flowzati.archone.inventory.movement.application.usecase.CompleteOutboundMovementsUsecase;
import com.flowzati.archone.inventory.movement.application.usecase.UnreserveStockOperationUsecase;
import com.flowzati.archone.inventory.movement.infrastructure.messaging.StockOperationCompletedIntegrationEventAdapter;
import com.flowzati.archone.inventory.movement.infrastructure.messaging.StockOperationLifecycleChangedIntegrationEventAdapter;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jdbc.store.CommittableStockStoreAdapter;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jdbc.store.StockOperationRecordStoreAdapter;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.repository.JpaStockMoveLineRepository;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.repository.JpaStockMoveRepository;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.repository.JpaStockOperationRepository;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.repository.JpaStockOperationTypeRepository;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.store.StockMoveLineStoreAdapter;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.store.StockMoveStoreAdapter;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.store.StockOperationStoreAdapter;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.store.StockOperationTypeStoreAdapter;
import com.flowzati.archone.messaging.events.IntegrationEvent;
import com.flowzati.archone.messaging.events.IntegrationEventPublication;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.testsupport.MovementFixtures;
import com.flowzati.archone.testsupport.OrderFixtures;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import jakarta.persistence.EntityManager;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@DataJpaTest(properties = "spring.data.jpa.repositories.enabled=false", showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
@ActiveProfiles("test")
@Import({
    PostgreSQLTestConfiguration.class,
    StockOperationStoreAdapter.class,
    StockOperationRecordStoreAdapter.class,
    StockMoveStoreAdapter.class,
    StockMoveLineStoreAdapter.class,
    StockQuantStoreAdapter.class,
    StockRecordStoreAdapter.class,
    StockAllocationSupplyStoreAdapter.class,
    MixedExpiryLocationStoreAdapter.class,
    StockOperationTypeStoreAdapter.class,
    StockReservationCandidateStoreAdapter.class,
    OwnerAllocationPolicyStoreAdapter.class,
    StockAssignmentService.class,
    ReturnShortReservationUsecase.class,
    ReservedStockCheckInteractor.class,
    CommittableStockStoreAdapter.class,
    ShipCompleteFefoStockAllocationPlanner.class,
    StockReservationService.class,
    StockReservedIntegrationEventAdapter.class,
    StockReservationLostIntegrationEventAdapter.class,
    StockOperationAssignedIntegrationEventAdapter.class,
    StockOperationLifecycleChangedIntegrationEventAdapter.class,
    StockOperationCompletedIntegrationEventAdapter.class,
    UnreserveStockOperationUsecase.class,
    StockOperationUnreserveService.class,
    CompleteOutboundMovementsUsecase.class,
    StockOperationAssignmentPersistenceIntegrationTest.RepositoryConfiguration.class
})
@DisplayName("Assign operation PostgreSQL transaction")
class StockOperationAssignmentPersistenceIntegrationTest {

    private static final UUID STOCK_OPERATION_ID = uuid(1);
    private static final UUID MOVE_1 = uuid(11);
    private static final UUID MOVE_2 = uuid(12);
    private static final UUID QUANT_1 = uuid(21);
    private static final UUID QUANT_2 = uuid(22);
    private static final UUID ORDER_ID = uuid(50);
    private static final UUID SHIPMENT_ID = uuid(60);
    private static final Instant ENQUEUED_AT = Instant.parse("2026-08-27T01:00:00Z");
    private static final Instant ASSIGNED_AT = Instant.parse("2026-08-27T02:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-08-27");

    @Autowired
    private StockReservationService stockReservationService;

    @Autowired
    private StockAssignmentService stockAssignmentService;

    @Autowired
    private ReservedStockCheckInteractor reservedStockCheckInteractor;

    @MockitoBean
    private BusinessClock businessClock;

    @Autowired
    private UnreserveStockOperationUsecase unreserveOperation;

    @Autowired
    private CompleteOutboundMovementsUsecase completeOperation;

    @Autowired
    private StockOperationStore stockOperationStore;

    @Autowired
    private StockMoveStore stockMoveStore;

    @Autowired
    private CommittableStockStore committableStockStore;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @MockitoBean
    private IntegrationEventPublisher eventPublisher;

    @Autowired
    private OwnerAllocationPolicyStore ownerAllocationPolicyStore;

    @BeforeEach
    void seedConfirmedGroupAndStock() {
        when(businessClock.today()).thenReturn(TODAY);
        when(businessClock.instant()).thenReturn(ASSIGNED_AT);
        OrderFixtures.seedCatalog(jdbcTemplate, OrderFixtures.OWNER_ID, "SKU-A");
        ownerAllocationPolicyStore.save(OrderFixtures.OWNER_ID, AllocationSequencePolicy.FIFO);
        jdbcTemplate.update(
                """
        INSERT INTO stock_operations
            (id, stock_operation_type_id, direction, owner_id,
             source_type, source_id, allocation_unit_key, policy_code, enqueued_at,
             from_location_id, to_location_id, dispatch_by, release_priority, state, version)
        VALUES (?, ?, 'OUTBOUND', ?, 'ORDER', ?, 'PRIMARY', 'SHIP_COMPLETE', ?, ?, ?, ?, 50, 'CONFIRMED', 0)
        """,
                STOCK_OPERATION_ID,
                MovementFixtures.OUTBOUND_TYPE_ID,
                OrderFixtures.OWNER_ID,
                ORDER_ID.toString(),
                Timestamp.from(ENQUEUED_AT),
                OrderFixtures.LOCATION_ID,
                MovementFixtures.CUSTOMERS_LOCATION_ID,
                Timestamp.from(ENQUEUED_AT.plusSeconds(3600)));
        insertMove(MOVE_1, uuid(51), 1, 2);
        insertMove(MOVE_2, uuid(52), 2, 4);
        insertQuant(QUANT_1, LocalDate.parse("2026-09-01"), 3);
        insertQuant(QUANT_2, LocalDate.parse("2026-10-01"), 5);
        entityManager.clear();
    }

    @Test
    @DisplayName("貨分散在兩個儲位時應合併配給同一張訂單，結果與重送都帶出每批的儲位")
    void assignsFromSeveralLocationsAndReportsEachPickLocation() {
        UUID secondLocation = uuid(70);
        jdbcTemplate.update(
                "INSERT INTO stock_locations (id, facility_id, code, name, usage) VALUES (?, ?, 'B-02', 'B-02', 'INTERNAL')",
                secondLocation,
                OrderFixtures.FACILITY_ID);
        jdbcTemplate.update("UPDATE stock_quants SET location_id = ? WHERE id = ?", secondLocation, QUANT_2);
        entityManager.clear();
        assertThat(reserve()).isTrue();

        var committed = assign(ASSIGNED_AT);
        entityManager.flush();
        jdbcTemplate.execute("SET CONSTRAINTS ALL IMMEDIATE");

        assertThat(committed.moves().stream().flatMap(move -> move.moveLines().stream()))
                .extracting(line -> line.stockQuantId(), line -> line.locationId(), line -> line.quantity())
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(QUANT_1, OrderFixtures.LOCATION_ID, 2),
                        org.assertj.core.groups.Tuple.tuple(QUANT_1, OrderFixtures.LOCATION_ID, 1),
                        org.assertj.core.groups.Tuple.tuple(QUANT_2, secondLocation, 3));
        assertThat(committed.moves().stream().flatMap(move -> move.moveLines().stream()))
                .as("兩個儲位各只有一種效期，不用分辨")
                .noneMatch(line -> line.mixedExpiry());
        assertThat(assign(ASSIGNED_AT)).isEqualTo(committed);
    }

    @Test
    @DisplayName("每一筆帶上要拿的效期；同一個儲位同一個商品還有別的效期時標記出來，重送時依當下的庫存重算")
    void reportsExpiryDatesAndLocationsHoldingSeveralOfThem() {
        assertThat(reserve()).isTrue();

        var committed = assign(ASSIGNED_AT);
        entityManager.flush();

        assertThat(committed.moves().stream().flatMap(move -> move.moveLines().stream()))
                .extracting(line -> line.stockQuantId(), line -> line.expiryDate(), line -> line.mixedExpiry())
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(QUANT_1, LocalDate.parse("2026-09-01"), true),
                        org.assertj.core.groups.Tuple.tuple(QUANT_1, LocalDate.parse("2026-09-01"), true),
                        org.assertj.core.groups.Tuple.tuple(QUANT_2, LocalDate.parse("2026-10-01"), true));

        // 另一種效期搬到別的儲位，原儲位留下一列數量為零的舊效期：都不算「還有別的效期」。
        UUID secondLocation = uuid(70);
        jdbcTemplate.update(
                "INSERT INTO stock_locations (id, facility_id, code, name, usage) VALUES (?, ?, 'B-02', 'B-02', 'INTERNAL')",
                secondLocation,
                OrderFixtures.FACILITY_ID);
        jdbcTemplate.update("UPDATE stock_quants SET location_id = ? WHERE id = ?", secondLocation, QUANT_2);
        insertQuant(uuid(24), LocalDate.parse("2026-11-01"), 0);
        entityManager.clear();

        assertThat(assign(ASSIGNED_AT).moves().stream().flatMap(move -> move.moveLines().stream()))
                .noneMatch(line -> line.mixedExpiry());
    }

    @Test
    @DisplayName("assigns the existing group once and reconstructs a retry from retained move lines")
    void assignsAndReconstructsWithoutDoubleReservation() {
        assertThat(reserve()).isTrue();

        var committed = assign(ASSIGNED_AT);
        entityManager.flush();
        jdbcTemplate.execute("SET CONSTRAINTS ALL IMMEDIATE");

        assertThat(committed.moves())
                .extracting(move -> move.moveId(), move -> move.quantity())
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(MOVE_1, 2), org.assertj.core.groups.Tuple.tuple(MOVE_2, 4));
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT state FROM stock_operations WHERE id = ?", String.class, STOCK_OPERATION_ID))
                .isEqualTo("ASSIGNED");
        assertThat(jdbcTemplate.queryForList(
                        "SELECT state FROM stock_moves WHERE stock_operation_id = ? ORDER BY line_sequence",
                        String.class,
                        STOCK_OPERATION_ID))
                .containsExactly("ASSIGNED", "ASSIGNED");
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT SUM(quantity) FROM stock_move_lines line "
                                + "JOIN stock_moves move ON move.id = line.move_id WHERE move.stock_operation_id = ?",
                        Integer.class,
                        STOCK_OPERATION_ID))
                .isEqualTo(6);
        assertThat(reservedQuantity()).isEqualTo(6);

        ownerAllocationPolicyStore.save(OrderFixtures.OWNER_ID, AllocationSequencePolicy.DISPATCH_DATE_FIRST);
        var replay = assign(ASSIGNED_AT.plusSeconds(30));
        entityManager.flush();

        assertThat(replay).isEqualTo(committed);
        assertThat(reservedQuantity()).isEqualTo(6);
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM stock_move_lines line "
                                + "JOIN stock_moves move ON move.id = line.move_id WHERE move.stock_operation_id = ?",
                        Integer.class,
                        STOCK_OPERATION_ID))
                .isEqualTo(3);
        // 放行事件重送時再發布一次相同結果，讓 Outbound 補齊揀貨工作。
        assertThat(publishedEvents())
                .extracting(IntegrationEvent::eventType)
                .containsExactly(
                        OrderStockReservedIntegrationEvent.EVENT_TYPE,
                        OrderAllocationCommittedIntegrationEvent.EVENT_TYPE,
                        OrderAllocationCommittedIntegrationEvent.EVENT_TYPE);
    }

    @Test
    @DisplayName("unreserve removes current detail and returns the same operation and moves to confirmed")
    void unreservesTheAssignedGroupWithoutReplacingMovementIdentity() {
        assertThat(reserve()).isTrue();
        assign(ASSIGNED_AT);
        entityManager.flush();
        entityManager.clear();

        assertThat(unreserveOperation.execute(
                        new UnreserveStockOperationCommand(STOCK_OPERATION_ID, ASSIGNED_AT.plusSeconds(60))))
                .isTrue();
        entityManager.flush();
        jdbcTemplate.execute("SET CONSTRAINTS ALL IMMEDIATE");

        assertThat(jdbcTemplate.queryForObject(
                        "SELECT state FROM stock_operations WHERE id = ?", String.class, STOCK_OPERATION_ID))
                .isEqualTo("CONFIRMED");
        assertThat(jdbcTemplate.queryForList(
                        "SELECT id FROM stock_moves WHERE stock_operation_id = ? ORDER BY line_sequence",
                        UUID.class,
                        STOCK_OPERATION_ID))
                .containsExactly(MOVE_1, MOVE_2);
        assertThat(jdbcTemplate.queryForList(
                        "SELECT state FROM stock_moves WHERE stock_operation_id = ? ORDER BY line_sequence",
                        String.class,
                        STOCK_OPERATION_ID))
                .containsExactly("CONFIRMED", "CONFIRMED");
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM stock_move_lines line "
                                + "JOIN stock_moves move ON move.id = line.move_id WHERE move.stock_operation_id = ?",
                        Integer.class,
                        STOCK_OPERATION_ID))
                .isZero();
        assertThat(reservedQuantity()).isZero();
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT SUM(on_hand_quantity) FROM stock_quants WHERE id IN (?, ?)",
                        Integer.class,
                        QUANT_1,
                        QUANT_2))
                .isEqualTo(8);
    }

    @Test
    @DisplayName("收回時只拿掉儲位：數量仍然保留、可答應的數量不變，重新放行可以再指定一次")
    void unassignsLocationsAndKeepsTheReservation() {
        assertThat(reserve()).isTrue();
        int committableWhileReserved = committable();
        assign(ASSIGNED_AT);
        entityManager.flush();
        assertThat(committable()).isEqualTo(committableWhileReserved);

        assertThat(stockAssignmentService.unassign(STOCK_OPERATION_ID)).isTrue();
        entityManager.flush();
        jdbcTemplate.execute("SET CONSTRAINTS ALL IMMEDIATE");
        jdbcTemplate.execute("SET CONSTRAINTS ALL DEFERRED");

        assertThat(operationState()).isEqualTo("RESERVED");
        assertThat(jdbcTemplate.queryForList(
                        "SELECT state FROM stock_moves WHERE stock_operation_id = ? AND assigned_at IS NULL"
                                + " ORDER BY line_sequence",
                        String.class,
                        STOCK_OPERATION_ID))
                .containsExactly("RESERVED", "RESERVED");
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM stock_move_lines line "
                                + "JOIN stock_moves move ON move.id = line.move_id WHERE move.stock_operation_id = ?",
                        Integer.class,
                        STOCK_OPERATION_ID))
                .isZero();
        assertThat(reservedQuantity()).isZero();
        assertThat(committable()).as("這張單仍然佔著 6 件，別張單不能因為收回就多答應").isEqualTo(committableWhileReserved);
        assertThat(jdbcTemplate.queryForList(
                        "SELECT type FROM stock_operation_records WHERE stock_operation_id = ? ORDER BY recorded_at, id",
                        String.class,
                        STOCK_OPERATION_ID))
                .contains("LOCATIONS_ASSIGNED", "LOCATIONS_UNASSIGNED");

        // 重送不會再做一次，也不會多一筆紀錄。
        assertThat(stockAssignmentService.unassign(STOCK_OPERATION_ID)).isFalse();
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM stock_operation_records"
                                + " WHERE stock_operation_id = ? AND type = 'LOCATIONS_UNASSIGNED'",
                        Integer.class,
                        STOCK_OPERATION_ID))
                .isOne();

        assign(ASSIGNED_AT.plusSeconds(60));
        entityManager.flush();
        assertThat(operationState()).isEqualTo("ASSIGNED");
        assertThat(reservedQuantity()).isEqualTo(6);
    }

    @Test
    @DisplayName("completion consumes physical stock and retains exact move-line execution evidence")
    void completesTheAssignedGroupAndRetainsMoveLines() {
        assertThat(reserve()).isTrue();
        assign(ASSIGNED_AT);
        entityManager.flush();
        entityManager.clear();

        assertThat(completeOperation.execute(new CompleteOutboundMovementsCommand(
                        ORDER_ID,
                        SHIPMENT_ID,
                        STOCK_OPERATION_ID,
                        java.util.List.of(MOVE_1, MOVE_2),
                        ASSIGNED_AT.plusSeconds(60))))
                .isTrue();
        entityManager.flush();
        jdbcTemplate.execute("SET CONSTRAINTS ALL IMMEDIATE");

        assertThat(jdbcTemplate.queryForObject(
                        "SELECT state FROM stock_operations WHERE id = ?", String.class, STOCK_OPERATION_ID))
                .isEqualTo("DONE");
        assertThat(jdbcTemplate.queryForList(
                        "SELECT state FROM stock_moves WHERE stock_operation_id = ? ORDER BY line_sequence",
                        String.class,
                        STOCK_OPERATION_ID))
                .containsExactly("DONE", "DONE");
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM stock_move_lines line "
                                + "JOIN stock_moves move ON move.id = line.move_id WHERE move.stock_operation_id = ?",
                        Integer.class,
                        STOCK_OPERATION_ID))
                .isEqualTo(3);
        assertThat(reservedQuantity()).isZero();
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT SUM(on_hand_quantity) FROM stock_quants WHERE id IN (?, ?)",
                        Integer.class,
                        QUANT_1,
                        QUANT_2))
                .isEqualTo(2);

        entityManager.clear();
        assertThat(completeOperation.execute(new CompleteOutboundMovementsCommand(
                        ORDER_ID,
                        SHIPMENT_ID,
                        STOCK_OPERATION_ID,
                        java.util.List.of(MOVE_1, MOVE_2),
                        ASSIGNED_AT.plusSeconds(120))))
                .isFalse();
    }

    @Test
    @DisplayName("保留只答應數量：庫存列的已指定數量不變，也沒有搬運明細")
    void reservesQuantitiesWithoutChoosingLocations() {
        assertThat(reserve()).isTrue();
        entityManager.flush();
        jdbcTemplate.execute("SET CONSTRAINTS ALL IMMEDIATE");

        assertThat(operationState()).isEqualTo("RESERVED");
        assertThat(reservedQuantity()).isZero();
        assertThat(committableStockStore.findInFacility(OrderFixtures.OWNER_ID, OrderFixtures.FACILITY_ID, TODAY))
                .containsExactly(new CommittableStockView("SKU-A", 6, 2));
    }

    @Test
    @DisplayName("保留後才進來、效期更早的貨，派工時先拿")
    void usesEarlierExpiringStockThatArrivedAfterTheReservation() {
        assertThat(reserve()).isTrue();
        UUID newcomer = uuid(23);
        insertQuant(newcomer, LocalDate.parse("2026-08-28"), 6);

        var assignment = assign(ASSIGNED_AT);
        entityManager.flush();

        assertThat(assignment.moves().stream().flatMap(move -> move.moveLines().stream()))
                .allSatisfy(line -> assertThat(line.stockQuantId()).isEqualTo(newcomer));
    }

    @Test
    @DisplayName("保留後貨到期：整張退回等待，補貨後重新保留並能指定儲位")
    void returnsToWaitingWhenReservedStockExpiresAndRecoversAfterRestock() {
        assertThat(reserve()).isTrue();
        LocalDate later = LocalDate.parse("2026-09-15");
        when(businessClock.today()).thenReturn(later);

        assertThat(stockAssignmentService
                        .assign(STOCK_OPERATION_ID, null, later, ASSIGNED_AT)
                        .outcome())
                .isEqualTo(StockAssignmentOutcome.WAITING_FOR_STOCK);
        entityManager.flush();
        jdbcTemplate.execute("SET CONSTRAINTS ALL IMMEDIATE");
        jdbcTemplate.execute("SET CONSTRAINTS ALL DEFERRED");
        assertThat(operationState()).isEqualTo("CONFIRMED");
        assertThat(reservedQuantity()).isZero();
        assertThat(publishedEvents().getLast()).isInstanceOf(OrderStockReservationLostIntegrationEvent.class);
        assertThat(reserve()).isFalse();

        insertQuant(uuid(24), LocalDate.parse("2026-12-01"), 1);
        assertThat(reserve()).isTrue();
        assertThat(stockAssignmentService
                        .assign(STOCK_OPERATION_ID, null, later, ASSIGNED_AT)
                        .outcome())
                .isEqualTo(StockAssignmentOutcome.ASSIGNED);
        entityManager.flush();
        assertThat(operationState()).isEqualTo("ASSIGNED");
    }

    @Test
    @DisplayName("每天檢查：貨不夠新鮮時只退回排最後面的單，前面的單照樣保留；夠的時候不動")
    void dailyCheckReturnsOnlyTheLastReservationThatIsShort() {
        assertThat(reserve()).isTrue();
        UUID laterOperation = uuid(2);
        jdbcTemplate.update("""
                INSERT INTO stock_operations
                    (id, stock_operation_type_id, direction, owner_id, source_type, source_id, allocation_unit_key,
                     policy_code, enqueued_at, from_location_id, to_location_id, dispatch_by, release_priority, state,
                     version)
                SELECT ?, stock_operation_type_id, direction, owner_id, source_type, ?, allocation_unit_key, policy_code,
                       enqueued_at + INTERVAL '1 hour', from_location_id, to_location_id, dispatch_by, release_priority,
                       'RESERVED', 0
                  FROM stock_operations WHERE id = ?
                """, laterOperation, uuid(53).toString(), STOCK_OPERATION_ID);
        jdbcTemplate.update("""
                INSERT INTO stock_moves
                    (id, stock_operation_id, owner_id, sku_code, from_location_id, to_location_id, source_line_id,
                     line_sequence, demand_quantity, state, created_at, version, min_remaining_days, min_expiry_date)
                SELECT ?, ?, owner_id, sku_code, from_location_id, to_location_id, ?, 1, 2, 'RESERVED', created_at, 0,
                       30, DATE '2026-09-26'
                  FROM stock_moves WHERE id = ?
                """, uuid(13), laterOperation, uuid(54).toString(), MOVE_1);
        entityManager.clear();

        reservedStockCheckInteractor.execute();
        entityManager.flush();
        assertThat(states(STOCK_OPERATION_ID, laterOperation))
                .as("8 件夠給 6 + 2 件")
                .containsExactly("RESERVED", "RESERVED");

        // 換了一天：較新的那一批效期 2026-10-01，只剩 29 天，不夠後面那張單要的 30 天；前面那張還是收。
        when(businessClock.today()).thenReturn(LocalDate.parse("2026-09-02"));
        insertQuant(uuid(25), LocalDate.parse("2026-09-20"), 5);
        reservedStockCheckInteractor.execute();
        entityManager.flush();
        jdbcTemplate.execute("SET CONSTRAINTS ALL IMMEDIATE");

        assertThat(states(STOCK_OPERATION_ID, laterOperation)).containsExactly("RESERVED", "CONFIRMED");
        assertThat(publishedEvents())
                .filteredOn(OrderStockReservationLostIntegrationEvent.class::isInstance)
                .singleElement()
                .satisfies(
                        event -> assertThat(((OrderStockReservationLostIntegrationEvent) event).getStockOperationId())
                                .isEqualTo(laterOperation));
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM stock_operation_records WHERE type = 'RESERVATION_LOST'", Integer.class))
                .isOne();
    }

    private List<String> states(UUID... stockOperationIds) {
        return java.util.Arrays.stream(stockOperationIds)
                .map(id -> jdbcTemplate.queryForObject(
                        "SELECT state FROM stock_operations WHERE id = ?", String.class, id))
                .toList();
    }

    private boolean reserve() {
        var operation = stockOperationStore.findById(STOCK_OPERATION_ID).orElseThrow();
        var moves = stockMoveStore.findOrderedByStockOperationId(STOCK_OPERATION_ID);
        boolean reserved = stockReservationService
                .reserve(StockOperationDemandFactory.from(OrderFixtures.FACILITY_ID, operation, moves), Map.of())
                .isEmpty();
        entityManager.flush();
        return reserved;
    }

    private StockOperationAssignmentResult assign(Instant assignedAt) {
        return stockAssignmentService
                .assign(STOCK_OPERATION_ID, null, TODAY, assignedAt)
                .assignment()
                .orElseThrow();
    }

    private int committable() {
        entityManager.flush();
        return committableStockStore
                .lockAndFind(OrderFixtures.OWNER_ID, OrderFixtures.FACILITY_ID, Set.of("SKU-A"), TODAY)
                .get("SKU-A")
                .quantityFor(TODAY);
    }

    private String operationState() {
        return jdbcTemplate.queryForObject(
                "SELECT state FROM stock_operations WHERE id = ?", String.class, STOCK_OPERATION_ID);
    }

    private List<IntegrationEvent> publishedEvents() {
        ArgumentCaptor<IntegrationEventPublication> published =
                ArgumentCaptor.forClass(IntegrationEventPublication.class);
        verify(eventPublisher, atLeastOnce()).publish(published.capture());
        return published.getAllValues().stream()
                .map(IntegrationEventPublication::event)
                .toList();
    }

    private void insertMove(UUID moveId, UUID sourceLineId, int sequence, int quantity) {
        jdbcTemplate.update(
                """
        INSERT INTO stock_moves
            (id, stock_operation_id, owner_id, sku_code, from_location_id, to_location_id,
             source_line_id, line_sequence, demand_quantity, state, created_at, assigned_at, version)
        VALUES (?, ?, ?, 'SKU-A', ?, ?, ?, ?, ?, 'CONFIRMED', ?, NULL, 0)
        """,
                moveId,
                STOCK_OPERATION_ID,
                OrderFixtures.OWNER_ID,
                OrderFixtures.LOCATION_ID,
                MovementFixtures.CUSTOMERS_LOCATION_ID,
                sourceLineId.toString(),
                sequence,
                quantity,
                Timestamp.from(ENQUEUED_AT));
    }

    private void insertQuant(UUID quantId, LocalDate expiryDate, int onHand) {
        jdbcTemplate.update(
                """
        INSERT INTO stock_quants
            (id, owner_id, location_id, sku_code, in_date, expiry_date,
             on_hand_quantity, reserved_quantity, version)
        VALUES (?, ?, ?, 'SKU-A', ?, ?, ?, 0, 0)
        """,
                quantId,
                OrderFixtures.OWNER_ID,
                OrderFixtures.LOCATION_ID,
                Date.valueOf("2026-08-01"),
                Date.valueOf(expiryDate),
                onHand);
    }

    private int reservedQuantity() {
        return jdbcTemplate.queryForObject(
                "SELECT SUM(reserved_quantity) FROM stock_quants WHERE id IN (?, ?)", Integer.class, QUANT_1, QUANT_2);
    }

    private static UUID uuid(int seed) {
        return UUID.fromString(String.format("00000000-0000-7000-8000-%012d", seed));
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableJpaRepositories(
            basePackageClasses = {
                JpaStockOperationRepository.class,
                JpaStockMoveRepository.class,
                JpaStockMoveLineRepository.class,
                JpaStockQuantRepository.class,
                JpaStockOperationTypeRepository.class
            })
    static class RepositoryConfiguration {}
}
