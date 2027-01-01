package com.flowzati.archone.inventory.reservation.assignment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.allocation.application.invocation.AssignStockLocationsCommand;
import com.flowzati.archone.inventory.allocation.application.invocation.ReserveNextStockOperationCommand;
import com.flowzati.archone.inventory.allocation.application.service.PickShortageService;
import com.flowzati.archone.inventory.allocation.application.service.StockAssignmentService;
import com.flowzati.archone.inventory.allocation.application.service.StockReservationCoordinator;
import com.flowzati.archone.inventory.allocation.application.service.StockReservationService;
import com.flowzati.archone.inventory.allocation.application.state.ReservationQueueKey;
import com.flowzati.archone.inventory.allocation.application.store.OwnerAllocationPolicyStore;
import com.flowzati.archone.inventory.allocation.application.usecase.AssignStockLocationsUsecase;
import com.flowzati.archone.inventory.allocation.application.usecase.ReserveNextStockOperationUsecase;
import com.flowzati.archone.inventory.allocation.domain.enums.AllocationSequencePolicy;
import com.flowzati.archone.inventory.allocation.domain.service.ShipCompleteFefoStockAllocationPlanner;
import com.flowzati.archone.inventory.allocation.infrastructure.messaging.PickShortageReassignedIntegrationEventAdapter;
import com.flowzati.archone.inventory.allocation.infrastructure.messaging.PickShortageWaitingIntegrationEventAdapter;
import com.flowzati.archone.inventory.allocation.infrastructure.messaging.StockOperationAssignedIntegrationEventAdapter;
import com.flowzati.archone.inventory.allocation.infrastructure.messaging.StockReservationLostIntegrationEventAdapter;
import com.flowzati.archone.inventory.allocation.infrastructure.messaging.StockReservedIntegrationEventAdapter;
import com.flowzati.archone.inventory.allocation.infrastructure.persistence.jdbc.store.MixedExpiryLocationStoreAdapter;
import com.flowzati.archone.inventory.allocation.infrastructure.persistence.jdbc.store.OwnerAllocationPolicyStoreAdapter;
import com.flowzati.archone.inventory.allocation.infrastructure.persistence.jdbc.store.StockAllocationSupplyStoreAdapter;
import com.flowzati.archone.inventory.allocation.infrastructure.persistence.jdbc.store.StockReservationCandidateStoreAdapter;
import com.flowzati.archone.inventory.balance.infrastructure.persistence.jpa.repository.JpaStockQuantRepository;
import com.flowzati.archone.inventory.balance.infrastructure.persistence.jpa.store.StockQuantStoreAdapter;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jdbc.store.CommittableStockStoreAdapter;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jdbc.store.PickShortageStoreAdapter;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jdbc.store.StockOperationRecordStoreAdapter;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jdbc.store.StockRecountStoreAdapter;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.repository.JpaStockMoveLineRepository;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.repository.JpaStockMoveRepository;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.repository.JpaStockOperationRepository;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.repository.JpaStockOperationTypeRepository;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.store.StockMoveLineStoreAdapter;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.store.StockMoveStoreAdapter;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.store.StockOperationStoreAdapter;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.store.StockOperationTypeStoreAdapter;
import com.flowzati.archone.messaging.events.IntegrationEventPublication;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.testsupport.MovementFixtures;
import com.flowzati.archone.testsupport.OrderFixtures;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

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
    StockAllocationSupplyStoreAdapter.class,
    MixedExpiryLocationStoreAdapter.class,
    StockOperationTypeStoreAdapter.class,
    StockReservationCandidateStoreAdapter.class,
    OwnerAllocationPolicyStoreAdapter.class,
    StockAssignmentService.class,
    CommittableStockStoreAdapter.class,
    ShipCompleteFefoStockAllocationPlanner.class,
    StockReservationService.class,
    StockReservedIntegrationEventAdapter.class,
    StockReservationLostIntegrationEventAdapter.class,
    AssignStockLocationsUsecase.class,
    ReserveNextStockOperationUsecase.class,
    StockReservationCoordinator.class,
    PickShortageService.class,
    PickShortageStoreAdapter.class,
    StockRecountStoreAdapter.class,
    PickShortageReassignedIntegrationEventAdapter.class,
    PickShortageWaitingIntegrationEventAdapter.class,
    StockOperationAssignedIntegrationEventAdapter.class,
    StockOperationAssignmentRollbackIntegrationTest.RepositoryConfiguration.class
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("Assign operation PostgreSQL rollback")
class StockOperationAssignmentRollbackIntegrationTest {

    private static final UUID STOCK_OPERATION_ID = uuid(1);
    private static final UUID MOVE_ID = uuid(11);
    private static final UUID QUANT_ID = uuid(21);
    private static final Instant ENQUEUED_AT = Instant.parse("2026-08-27T01:00:00Z");
    private static final Instant ASSIGNED_AT = Instant.parse("2026-08-27T02:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-08-27");

    @Autowired
    private ReserveNextStockOperationUsecase reserveNextStockOperationUsecase;

    @Autowired
    private AssignStockLocationsUsecase assignStockLocationsUsecase;

    @MockitoBean
    private BusinessClock businessClock;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @MockitoBean
    private IntegrationEventPublisher eventPublisher;

    @Autowired
    private OwnerAllocationPolicyStore ownerAllocationPolicyStore;

    @BeforeEach
    void seedConfirmedGroupAndStock() {
        when(businessClock.today()).thenReturn(TODAY);
        when(businessClock.instant()).thenReturn(ASSIGNED_AT);
        removeFailureConstraints();
        clearScenario();
        OrderFixtures.seedCatalog(jdbcTemplate, OrderFixtures.OWNER_ID, "SKU-A");
        ownerAllocationPolicyStore.save(OrderFixtures.OWNER_ID, AllocationSequencePolicy.FIFO);
        transactionTemplate.executeWithoutResult(ignored -> {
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
                    uuid(50).toString(),
                    Timestamp.from(ENQUEUED_AT),
                    OrderFixtures.LOCATION_ID,
                    MovementFixtures.CUSTOMERS_LOCATION_ID,
                    Timestamp.from(ENQUEUED_AT.plusSeconds(3600)));
            jdbcTemplate.update(
                    """
        INSERT INTO stock_moves
            (id, stock_operation_id, owner_id, sku_code, from_location_id, to_location_id,
             source_line_id, line_sequence, demand_quantity, state, created_at, assigned_at, version)
        VALUES (?, ?, ?, 'SKU-A', ?, ?, ?, 1, 3, 'CONFIRMED', ?, NULL, 0)
        """,
                    MOVE_ID,
                    STOCK_OPERATION_ID,
                    OrderFixtures.OWNER_ID,
                    OrderFixtures.LOCATION_ID,
                    MovementFixtures.CUSTOMERS_LOCATION_ID,
                    uuid(51).toString(),
                    Timestamp.from(ENQUEUED_AT));
        });
        jdbcTemplate.update(
                """
        INSERT INTO stock_quants
            (id, owner_id, location_id, sku_code, in_date, expiry_date,
             on_hand_quantity, reserved_quantity, version)
        VALUES (?, ?, ?, 'SKU-A', ?, ?, 3, 0, 0)
        """,
                QUANT_ID,
                OrderFixtures.OWNER_ID,
                OrderFixtures.LOCATION_ID,
                Date.valueOf("2026-08-01"),
                Date.valueOf("2026-12-31"));
    }

    @AfterEach
    void cleanScenario() {
        removeFailureConstraints();
        clearScenario();
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @EnumSource(
            value = WriteFailure.class,
            names = {"MOVE_STATE", "STOCK_OPERATION_STATE", "PUBLICATION"})
    @DisplayName("保留時任何一筆寫入或發布失敗，都回到原本的等待狀態")
    void rollsBackEveryReservationWrite(WriteFailure failure) {
        assertRollsBack(
                failure,
                () -> reserveNextStockOperationUsecase.execute(new ReserveNextStockOperationCommand(
                        new ReservationQueueKey(OrderFixtures.OWNER_ID, OrderFixtures.FACILITY_ID, "SKU-A"))));
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @EnumSource(WriteFailure.class)
    @DisplayName("指定儲位時任何一筆寫入或發布失敗，都回到原本的已保留狀態")
    void rollsBackEveryAssignmentWrite(WriteFailure failure) {
        assertThat(reserveNextStockOperationUsecase.execute(new ReserveNextStockOperationCommand(
                        new ReservationQueueKey(OrderFixtures.OWNER_ID, OrderFixtures.FACILITY_ID, "SKU-A"))))
                .isTrue();

        assertRollsBack(
                failure,
                () -> assignStockLocationsUsecase.execute(new AssignStockLocationsCommand(STOCK_OPERATION_ID, null)));
    }

    private void assertRollsBack(WriteFailure failure, ThrowableAssert.ThrowingCallable action) {
        WriteSnapshot before = snapshot();
        if (failure == WriteFailure.PUBLICATION) {
            doThrow(new IllegalStateException(failure.constraintName()))
                    .when(eventPublisher)
                    .publish(any(IntegrationEventPublication.class));
        } else {
            failure.install(jdbcTemplate);
        }

        Throwable thrown = catchThrowable(action);

        assertThat(thrown).isNotNull();
        assertThat(rootCause(thrown).getMessage()).contains(failure.constraintName());
        assertThat(snapshot()).isEqualTo(before);
    }

    private WriteSnapshot snapshot() {
        return new WriteSnapshot(
                jdbcTemplate.queryForObject(
                        "SELECT state FROM stock_operations WHERE id = ?", String.class, STOCK_OPERATION_ID),
                jdbcTemplate.queryForObject("SELECT state FROM stock_moves WHERE id = ?", String.class, MOVE_ID),
                jdbcTemplate.queryForObject(
                        "SELECT reserved_quantity FROM stock_quants WHERE id = ?", Integer.class, QUANT_ID),
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM stock_move_lines WHERE move_id = ?", Integer.class, MOVE_ID),
                jdbcTemplate.queryForObject("SELECT COUNT(*) FROM event_outbox", Integer.class));
    }

    private void clearScenario() {
        jdbcTemplate.execute("DELETE FROM event_outbox");
        transactionTemplate.executeWithoutResult(ignored -> {
            // 操作紀錄不准刪除，只能整張清空。
            jdbcTemplate.execute("TRUNCATE stock_operation_record_lines, stock_operation_records");
            jdbcTemplate.execute("DELETE FROM stock_move_lines");
            jdbcTemplate.execute("DELETE FROM stock_moves");
            jdbcTemplate.execute("DELETE FROM stock_operations");
        });
        jdbcTemplate.execute("DELETE FROM stock_quants");
    }

    private void removeFailureConstraints() {
        for (WriteFailure failure : WriteFailure.values()) {
            failure.remove(jdbcTemplate);
        }
    }

    private static Throwable rootCause(Throwable failure) {
        Throwable current = failure;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private record WriteSnapshot(
            String pickingState, String moveState, int reservedQuantity, int moveLineCount, int outboxCount) {}

    private enum WriteFailure {
        COUNTER("stock_quants", "reserved_quantity = 0", "ck_test_reject_assignment_counter"),
        MOVE_LINE("stock_move_lines", "false", "ck_test_reject_assignment_move_line"),
        MOVE_STATE("stock_moves", "false", "ck_test_reject_assignment_move_state"),
        STOCK_OPERATION_STATE("stock_operations", "false", "ck_test_reject_assignment_stock_operation_state"),
        PUBLICATION(null, null, "test_reject_assignment_publication");

        private final String table;
        private final String predicate;
        private final String constraintName;

        WriteFailure(String table, String predicate, String constraintName) {
            this.table = table;
            this.predicate = predicate;
            this.constraintName = constraintName;
        }

        void install(JdbcTemplate jdbcTemplate) {
            jdbcTemplate.execute("ALTER TABLE " + table + " ADD CONSTRAINT " + constraintName + " CHECK (" + predicate
                    + ") NOT VALID");
        }

        void remove(JdbcTemplate jdbcTemplate) {
            if (table != null) {
                jdbcTemplate.execute("ALTER TABLE " + table + " DROP CONSTRAINT IF EXISTS " + constraintName);
            }
        }

        String constraintName() {
            return constraintName;
        }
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
