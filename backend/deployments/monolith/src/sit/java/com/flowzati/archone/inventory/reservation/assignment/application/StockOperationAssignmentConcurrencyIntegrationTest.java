package com.flowzati.archone.inventory.reservation.assignment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.allocation.application.enums.StockAssignmentOutcome;
import com.flowzati.archone.inventory.allocation.application.result.StockLocationAssignment;
import com.flowzati.archone.inventory.allocation.application.service.StockAssignmentService;
import com.flowzati.archone.inventory.allocation.application.service.StockReservationService;
import com.flowzati.archone.inventory.allocation.application.store.OwnerAllocationPolicyStore;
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
import com.flowzati.archone.inventory.balance.infrastructure.persistence.jpa.repository.JpaStockQuantRepository;
import com.flowzati.archone.inventory.balance.infrastructure.persistence.jpa.store.StockQuantStoreAdapter;
import com.flowzati.archone.inventory.movement.application.store.StockMoveStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationStore;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationState;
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
import com.flowzati.archone.messaging.events.IntegrationEventPublication;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.testsupport.MovementFixtures;
import com.flowzati.archone.testsupport.OrderFixtures;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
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
    StockOperationAssignedIntegrationEventAdapter.class,
    StockOperationAssignmentConcurrencyIntegrationTest.RepositoryConfiguration.class
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("Assign operation PostgreSQL concurrency")
class StockOperationAssignmentConcurrencyIntegrationTest {

    private static final UUID EARLIER_OPERATION = uuid(1);
    private static final UUID EARLIER_MOVE = uuid(11);
    private static final UUID LATER_OPERATION = uuid(2);
    private static final UUID LATER_MOVE = uuid(12);
    private static final UUID QUANT_ID = uuid(21);
    private static final Instant EARLIER_TIME = Instant.parse("2026-08-27T01:00:00Z");
    private static final Instant LATER_TIME = EARLIER_TIME.plusSeconds(1);
    private static final Instant ASSIGNED_AT = Instant.parse("2026-08-27T02:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-08-27");

    @Autowired
    private StockReservationService stockReservationService;

    @Autowired
    private StockAssignmentService stockAssignmentService;

    @MockitoBean
    private BusinessClock businessClock;

    @Autowired
    private StockOperationStore stockOperationStore;

    @Autowired
    private StockMoveStore stockMoveStore;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @MockitoBean
    private IntegrationEventPublisher eventPublisher;

    @Autowired
    private OwnerAllocationPolicyStore ownerAllocationPolicyStore;

    @BeforeEach
    void prepareDatabase() {
        when(businessClock.today()).thenReturn(TODAY);
        when(businessClock.instant()).thenReturn(ASSIGNED_AT);
        clearScenario();
        OrderFixtures.seedCatalog(jdbcTemplate, OrderFixtures.OWNER_ID, "SKU-HOT");
        ownerAllocationPolicyStore.save(OrderFixtures.OWNER_ID, AllocationSequencePolicy.FIFO);
    }

    @AfterEach
    void cleanDatabase() {
        clearScenario();
    }

    @Test
    @DisplayName("同一張單同時收到兩次放行，只指定一次儲位，兩次都回同一份結果")
    void assignsOneOperationExactlyOnce() throws Exception {
        seedGroup(EARLIER_OPERATION, EARLIER_MOVE, uuid(51), EARLIER_TIME);
        seedQuant(3);
        assertThat(reserve(EARLIER_OPERATION)).isTrue();

        List<StockLocationAssignment> results =
                runTogether(() -> assign(EARLIER_OPERATION), () -> assign(EARLIER_OPERATION));

        assertThat(results.getFirst()).isEqualTo(results.getLast());
        assertThat(results.getFirst().outcome()).isEqualTo(StockAssignmentOutcome.ASSIGNED);
        assertAssignedExactlyOnce(EARLIER_OPERATION, 3);
    }

    @RepeatedTest(20)
    @DisplayName("兩張單同時搶最後 10 箱，只有一張保留成功，另一張完整留在等待")
    void reservesTheLastStockForOnlyOneOperation() throws Exception {
        seedGroup(EARLIER_OPERATION, EARLIER_MOVE, uuid(51), EARLIER_TIME, 10);
        seedGroup(LATER_OPERATION, LATER_MOVE, uuid(52), LATER_TIME, 10);
        seedQuant(10);

        List<Boolean> reserved = runTogether(() -> reserve(EARLIER_OPERATION), () -> reserve(LATER_OPERATION));

        assertThat(reserved).containsExactlyInAnyOrder(true, false);
        UUID winner = reserved.getFirst() ? EARLIER_OPERATION : LATER_OPERATION;
        UUID loser = reserved.getFirst() ? LATER_OPERATION : EARLIER_OPERATION;
        assertStates(winner, "RESERVED");
        assertStates(loser, "CONFIRMED");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM stock_move_lines", Integer.class))
                .isZero();
        verify(eventPublisher, times(1)).publish(org.mockito.ArgumentMatchers.any(IntegrationEventPublication.class));
    }

    @RepeatedTest(20)
    @DisplayName("一張單正在指定儲位時，另一張單不能把同一批貨再答應一次")
    void doesNotPromiseStockThatIsBeingAssigned() throws Exception {
        seedGroup(EARLIER_OPERATION, EARLIER_MOVE, uuid(51), EARLIER_TIME);
        seedGroup(LATER_OPERATION, LATER_MOVE, uuid(52), LATER_TIME);
        seedQuant(3);
        assertThat(reserve(EARLIER_OPERATION)).isTrue();

        List<Object> results = runTogether(() -> assign(EARLIER_OPERATION).outcome(), () -> reserve(LATER_OPERATION));

        assertThat(results).containsExactly(StockAssignmentOutcome.ASSIGNED, false);
        assertAssignedExactlyOnce(EARLIER_OPERATION, 3);
        assertStates(LATER_OPERATION, "CONFIRMED");
    }

    @Test
    @DisplayName("交易開始時讀到的單已被別人指定，必須失敗而不是用舊資料寫回")
    void rejectsAnOperationLoadedBeforeConcurrentAssignment() throws Exception {
        seedGroup(EARLIER_OPERATION, EARLIER_MOVE, uuid(51), EARLIER_TIME);
        seedQuant(3);
        assertThat(reserve(EARLIER_OPERATION)).isTrue();
        var executor = Executors.newSingleThreadExecutor();
        try {
            Throwable failure = catchThrowable(() -> transactionTemplate.executeWithoutResult(ignored -> {
                assertThat(stockOperationStore
                                .findById(EARLIER_OPERATION)
                                .orElseThrow()
                                .state())
                        .isEqualTo(StockOperationState.RESERVED);
                try {
                    // This future returns only after the other thread's transaction has committed.
                    executor.submit(() -> assign(EARLIER_OPERATION)).get(10, TimeUnit.SECONDS);
                } catch (Exception exception) {
                    throw new AssertionError("Concurrent assignment did not commit", exception);
                }
                assign(EARLIER_OPERATION);
            }));
            assertThat(failure).isInstanceOf(org.springframework.dao.OptimisticLockingFailureException.class);
            assertThat(assign(EARLIER_OPERATION).outcome()).isEqualTo(StockAssignmentOutcome.ASSIGNED);
            assertAssignedExactlyOnce(EARLIER_OPERATION, 3);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("已保留的貨不會被後來更急的單拿走，貨主改排序設定也一樣")
    void keepsTheReservationDespiteNewUrgentDemandAndSettingChange() {
        ownerAllocationPolicyStore.save(OrderFixtures.OWNER_ID, AllocationSequencePolicy.DISPATCH_DATE_FIRST);
        seedGroup(EARLIER_OPERATION, EARLIER_MOVE, uuid(51), EARLIER_TIME);
        seedQuant(3);
        assertThat(reserve(EARLIER_OPERATION)).isTrue();
        seedGroup(LATER_OPERATION, LATER_MOVE, uuid(52), LATER_TIME);
        jdbcTemplate.update(
                "UPDATE stock_operations SET dispatch_by = ? WHERE id = ?",
                Timestamp.from(EARLIER_TIME),
                LATER_OPERATION);
        ownerAllocationPolicyStore.save(OrderFixtures.OWNER_ID, AllocationSequencePolicy.FIFO);

        assertThat(reserve(LATER_OPERATION)).isFalse();
        assertThat(assign(EARLIER_OPERATION).outcome()).isEqualTo(StockAssignmentOutcome.ASSIGNED);
        assertAssignedExactlyOnce(EARLIER_OPERATION, 3);
    }

    private boolean reserve(UUID stockOperationId) {
        return Boolean.TRUE.equals(transactionTemplate.execute(ignored -> {
            var operation = stockOperationStore.findById(stockOperationId).orElseThrow();
            var moves = stockMoveStore.findOrderedByStockOperationId(stockOperationId);
            return stockReservationService
                    .reserve(StockOperationDemandFactory.from(OrderFixtures.FACILITY_ID, operation, moves), Map.of())
                    .isEmpty();
        }));
    }

    private StockLocationAssignment assign(UUID stockOperationId) {
        return transactionTemplate.execute(
                ignored -> stockAssignmentService.assign(stockOperationId, null, TODAY, ASSIGNED_AT));
    }

    private void seedGroup(UUID stockOperationId, UUID moveId, UUID sourceLineId, Instant enqueuedAt) {
        seedGroup(stockOperationId, moveId, sourceLineId, enqueuedAt, 3);
    }

    private void seedGroup(UUID stockOperationId, UUID moveId, UUID sourceLineId, Instant enqueuedAt, int quantity) {
        transactionTemplate.executeWithoutResult(ignored -> {
            jdbcTemplate.update(
                    """
            INSERT INTO stock_operations
                (id, stock_operation_type_id, direction, owner_id,
                 source_type, source_id, allocation_unit_key, policy_code, enqueued_at,
                 from_location_id, to_location_id, dispatch_by, release_priority, state, version)
            VALUES (?, ?, 'OUTBOUND', ?, 'ORDER', ?, 'PRIMARY', 'SHIP_COMPLETE', ?, ?, ?, ?, 50, 'CONFIRMED', 0)
            """,
                    stockOperationId,
                    MovementFixtures.OUTBOUND_TYPE_ID,
                    OrderFixtures.OWNER_ID,
                    uuid(stockOperationId.equals(EARLIER_OPERATION) ? 61 : 62).toString(),
                    Timestamp.from(enqueuedAt),
                    OrderFixtures.LOCATION_ID,
                    MovementFixtures.CUSTOMERS_LOCATION_ID,
                    Timestamp.from(enqueuedAt.plusSeconds(3600)));
            jdbcTemplate.update(
                    """
            INSERT INTO stock_moves
                (id, stock_operation_id, owner_id, sku_code, from_location_id, to_location_id,
                 source_line_id, line_sequence, demand_quantity, state, created_at, assigned_at, version)
            VALUES (?, ?, ?, 'SKU-HOT', ?, ?, ?, 1, ?, 'CONFIRMED', ?, NULL, 0)
            """,
                    moveId,
                    stockOperationId,
                    OrderFixtures.OWNER_ID,
                    OrderFixtures.LOCATION_ID,
                    MovementFixtures.CUSTOMERS_LOCATION_ID,
                    sourceLineId.toString(),
                    quantity,
                    Timestamp.from(enqueuedAt));
        });
    }

    private void seedQuant(int quantity) {
        jdbcTemplate.update(
                """
        INSERT INTO stock_quants
            (id, owner_id, location_id, sku_code, in_date, expiry_date,
             on_hand_quantity, reserved_quantity, version)
        VALUES (?, ?, ?, 'SKU-HOT', ?, ?, ?, 0, 0)
        """,
                QUANT_ID,
                OrderFixtures.OWNER_ID,
                OrderFixtures.LOCATION_ID,
                Date.valueOf("2026-08-01"),
                Date.valueOf("2026-12-31"),
                quantity);
    }

    private void assertAssignedExactlyOnce(UUID stockOperationId, int quantity) {
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT state FROM stock_operations WHERE id = ?", String.class, stockOperationId))
                .isEqualTo("ASSIGNED");
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM stock_move_lines line "
                                + "JOIN stock_moves move ON move.id = line.move_id WHERE move.stock_operation_id = ?",
                        Integer.class,
                        stockOperationId))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT reserved_quantity FROM stock_quants WHERE id = ?", Integer.class, QUANT_ID))
                .isEqualTo(quantity);
    }

    private void assertStates(UUID stockOperationId, String state) {
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT state FROM stock_operations WHERE id = ?", String.class, stockOperationId))
                .isEqualTo(state);
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT state FROM stock_moves WHERE stock_operation_id = ?", String.class, stockOperationId))
                .isEqualTo(state);
    }

    private static <T> List<T> runTogether(Callable<? extends T> first, Callable<? extends T> second) throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<T> firstResult = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return first.call();
            });
            Future<T> secondResult = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return second.call();
            });
            return List.of(firstResult.get(15, TimeUnit.SECONDS), secondResult.get(15, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

    private void clearScenario() {
        jdbcTemplate.execute("DELETE FROM event_outbox");
        jdbcTemplate.execute("DELETE FROM owner_allocation_policies");
        transactionTemplate.executeWithoutResult(ignored -> {
            // 操作紀錄不准刪除，只能整張清空。
            jdbcTemplate.execute("TRUNCATE stock_operation_record_lines, stock_operation_records");
            jdbcTemplate.execute("DELETE FROM stock_move_lines");
            jdbcTemplate.execute("DELETE FROM stock_moves");
            jdbcTemplate.execute("DELETE FROM stock_operations");
            jdbcTemplate.execute("DELETE FROM stock_quants");
        });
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
