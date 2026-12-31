package com.flowzati.archone.outbound.shipment.entrypoint.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.contracts.inventory.v1.InventoryEventDestinations;
import com.flowzati.archone.contracts.inventory.v1.OrderAllocationCommittedIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservationLostIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.OutboundEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.ShipmentCancelledIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentHandedOverIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentReleasedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentUnreleasedIntegrationEvent;
import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.DomainConflictException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.messaging.api.Message;
import com.flowzati.archone.messaging.api.MessageBuilder;
import com.flowzati.archone.messaging.events.EventMessageHeaders;
import com.flowzati.archone.messaging.events.IntegrationEvent;
import com.flowzati.archone.messaging.events.IntegrationEventSerializer;
import com.flowzati.archone.messaging.testsupport.ControllableMessageConsumerImplementation;
import com.flowzati.archone.outbound.picking.application.invocation.StartPickingWorkCommand;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.application.usecase.StartPickingWorkUsecase;
import com.flowzati.archone.outbound.picking.domain.enums.PickTaskStatus;
import com.flowzati.archone.outbound.process.application.invocation.CreatePickingWorkCommand;
import com.flowzati.archone.outbound.process.application.invocation.SimulatePickingToHandoverCommand;
import com.flowzati.archone.outbound.process.application.invocation.SimulateWaveReleaseCommand;
import com.flowzati.archone.outbound.process.application.invocation.UnreleaseShipmentCommand;
import com.flowzati.archone.outbound.process.application.usecase.CreatePickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ProcessDueShipmentsInteractor;
import com.flowzati.archone.outbound.process.application.usecase.ProcessOpenPickingWorksInteractor;
import com.flowzati.archone.outbound.process.application.usecase.SimulatePickingToHandoverUsecase;
import com.flowzati.archone.outbound.process.application.usecase.SimulateWaveReleaseUsecase;
import com.flowzati.archone.outbound.process.application.usecase.UnreleaseShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.invocation.CancelShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.result.ShipmentOrderSource;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentOrderSourceStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.application.usecase.CancelShipmentUsecase;
import com.flowzati.archone.outbound.shipment.domain.enums.CancelShipmentStatus;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentCancellationState;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
class OutboundFulfillmentHandoffTransactionIntegrationTest {

    private static final UUID STAFF_ID = IdGenerator.nextId();

    @Autowired
    private ControllableMessageConsumerImplementation transport;

    @Autowired
    private IntegrationEventSerializer serializer;

    @Autowired
    private ShipmentStore shipmentStore;

    /** 這裡直接送庫存事件，沒有對應的訂單；讀取訂單的部分由收單到出貨的整合測試驗證。 */
    @MockitoBean
    private ShipmentOrderSourceStore shipmentOrderSourceStore;

    @BeforeEach
    void provideOrderNumbers() {
        when(shipmentOrderSourceStore.findByOrderId(any()))
                .thenAnswer(call -> Optional.of(new ShipmentOrderSource(
                        "SO-" + call.getArgument(0), DeliveryMethod.OWN_FLEET, null, "100", "台北市測試路 1 號")));
    }

    @Autowired
    private PickingWorkStore pickingWorkStore;

    @Autowired
    private ProcessDueShipmentsInteractor processDueShipmentsInteractor;

    @Autowired
    private CreatePickingWorkUsecase createPickingWork;

    @Autowired
    private CancelShipmentUsecase cancelShipmentUsecase;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private ProcessOpenPickingWorksInteractor processOpenPickingWorksInteractor;

    @Autowired
    private SimulateWaveReleaseUsecase simulateWaveRelease;

    @Autowired
    private UnreleaseShipmentUsecase unreleaseShipmentUsecase;

    @Autowired
    private StartPickingWorkUsecase startPickingWorkUsecase;

    @Autowired
    private SimulatePickingToHandoverUsecase simulatePickingToHandover;

    @AfterEach
    void clearDatabase() {
        jdbcTemplate.update("DELETE FROM event_inbox");
        jdbcTemplate.update("DELETE FROM event_outbox");
        jdbcTemplate.update("DELETE FROM outbound_dispatches");
        jdbcTemplate.execute("TRUNCATE outbound_carton_records");
        jdbcTemplate.update("DELETE FROM outbound_cartons");
        jdbcTemplate.update("DELETE FROM outbound_packing_works");
        jdbcTemplate.update("DELETE FROM outbound_pick_tasks");
        jdbcTemplate.update("DELETE FROM outbound_picking_works");
        jdbcTemplate.update("DELETE FROM outbound_shipment_lines");
        // 波次與操作紀錄不准刪除，只能整張清空。
        jdbcTemplate.execute("TRUNCATE outbound_wave_shipments, outbound_waves");
        jdbcTemplate.execute("TRUNCATE outbound_shipment_records");
        jdbcTemplate.update("DELETE FROM outbound_shipments");
    }

    @Test
    void commitsInboxAndShipmentOnceForADuplicateDelivery() {
        UUID eventId = IdGenerator.nextId();
        UUID stockOperationId = IdGenerator.nextId();
        UUID orderId = IdGenerator.nextId();
        var event = event(eventId, stockOperationId, orderId);

        emit(event);
        emit(event);

        assertThat(inboxCount(eventId)).isOne();
        assertThat(count("outbound_shipments")).isOne();
        assertThat(count("outbound_shipment_lines")).isOne();
        assertThat(shipmentStore.findByStockOperationId(stockOperationId)).hasValueSatisfying(shipment -> {
            assertThat(shipment.stockOperationId()).isEqualTo(stockOperationId);
            assertThat(shipment.orderId()).isEqualTo(orderId);
            assertThat(shipment.status()).isEqualTo(ShipmentStatus.CREATED);
            assertThat(shipment.releasePriority()).isEqualTo(80);
            assertThat(shipment.lines()).hasSize(1);
        });
    }

    @Test
    void createsOnePickTaskPerLocationAndExpiryDateAndAcceptsTheSameAssignmentAgain() {
        UUID stockOperationId = IdGenerator.nextId();
        UUID firstLocation = IdGenerator.nextId();
        UUID secondLocation = IdGenerator.nextId();
        var reserved = event(IdGenerator.nextId(), stockOperationId, IdGenerator.nextId(), 7);
        emit(reserved);
        UUID shipmentId = shipmentIdOf(stockOperationId);
        release(shipmentId);
        assertThat(count("outbound_picking_works")).isZero();

        var picks = List.of(
                new OrderAllocationCommittedIntegrationEvent.BatchPick(IdGenerator.nextId(), firstLocation, 2),
                new OrderAllocationCommittedIntegrationEvent.BatchPick(
                        IdGenerator.nextId(), secondLocation, 3, LocalDate.of(2027, 3, 1), true),
                new OrderAllocationCommittedIntegrationEvent.BatchPick(
                        IdGenerator.nextId(), secondLocation, 1, LocalDate.of(2027, 6, 1), true),
                new OrderAllocationCommittedIntegrationEvent.BatchPick(IdGenerator.nextId(), firstLocation, 1));
        emit(assigned(reserved, picks));
        emit(assigned(reserved, picks));

        assertThat(count("outbound_picking_works")).isOne();
        UUID moveId = reserved.getMoves().getFirst().moveId();
        assertThat(jdbcTemplate.queryForList("""
                SELECT source_location_id::text || ' ' || requested_quantity || ' '
                       || COALESCE(expiry_date::text, '-') || ' ' || mixed_expiry
                  FROM outbound_pick_tasks
                """, String.class))
                .as("同一個儲位兩種效期各一筆任務，效期與要不要確認效期都存下來")
                .containsExactlyInAnyOrder(
                        firstLocation + " 3 - false",
                        secondLocation + " 3 2027-03-01 true",
                        secondLocation + " 1 2027-06-01 true");
        assertThat(shipmentStore.findById(shipmentId)).hasValueSatisfying(shipment -> {
            assertThat(shipment.lines()).singleElement().satisfies(line -> {
                assertThat(line.moveId()).isEqualTo(moveId);
                assertThat(line.quantity()).isEqualTo(7);
            });
            // 交運時庫存只認搬運編號，同一筆搬運不能重複出現。
            assertThat(com.flowzati.archone.outbound.dispatch.application.event.ShipmentHandedOver.from(
                                    shipment, reserved.getReservedAt())
                            .movementIds())
                    .containsExactly(moveId);
        });
    }

    @Test
    void waitsForStockAndIsReleasedAgainAfterStockIsReservedAgain() {
        UUID stockOperationId = IdGenerator.nextId();
        var reserved = event(IdGenerator.nextId(), stockOperationId, IdGenerator.nextId());
        emit(reserved);
        UUID shipmentId = shipmentIdOf(stockOperationId);
        release(shipmentId);
        UUID firstWave = shipmentStore.findById(shipmentId).orElseThrow().waveId();

        var lost = new OrderStockReservationLostIntegrationEvent(
                IdGenerator.nextId(), stockOperationId, reserved.getOrderId(), PostgreSQLTestConfiguration.NOW);
        emit(lost);
        emit(lost);
        assertThat(shipmentStore.findById(shipmentId))
                .hasValueSatisfying(
                        shipment -> assertThat(shipment.status()).isEqualTo(ShipmentStatus.WAITING_FOR_STOCK));
        processDueShipmentsInteractor.execute();
        assertThat(shipmentStore.findById(shipmentId))
                .hasValueSatisfying(
                        shipment -> assertThat(shipment.status()).isEqualTo(ShipmentStatus.WAITING_FOR_STOCK));

        emit(copyWithEventId(reserved, IdGenerator.nextId()));
        release(shipmentId);

        assertThat(count("outbound_shipments")).isOne();
        assertThat(shipmentStore.findById(shipmentId)).hasValueSatisfying(shipment -> {
            assertThat(shipment.status()).isEqualTo(ShipmentStatus.RELEASED);
            assertThat(shipment.waveId()).isNotEqualTo(firstWave);
        });
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM event_outbox WHERE aggregateid = ? AND type = ?",
                        Integer.class,
                        shipmentId.toString(),
                        ShipmentReleasedIntegrationEvent.EVENT_TYPE))
                .isEqualTo(2);
    }

    @Test
    void unreleaseRemovesUnstartedPickingWorkAndIgnoresLocationsOfTheOldRelease() {
        UUID stockOperationId = IdGenerator.nextId();
        var reserved = event(IdGenerator.nextId(), stockOperationId, IdGenerator.nextId());
        emit(reserved);
        UUID shipmentId = shipmentIdOf(stockOperationId);
        release(shipmentId);
        UUID firstWave = currentWaveOf(stockOperationId);
        var picks = List.of(
                new OrderAllocationCommittedIntegrationEvent.BatchPick(IdGenerator.nextId(), IdGenerator.nextId(), 3));
        emit(assigned(reserved, picks));
        assertThat(count("outbound_picking_works")).isOne();

        assertThat(unreleaseShipmentUsecase.execute(unreleaseCommand(shipmentId)))
                .isTrue();
        assertThat(unreleaseShipmentUsecase.execute(unreleaseCommand(shipmentId)))
                .as("重送不會再收回一次")
                .isFalse();

        assertThat(shipmentStore.findById(shipmentId)).hasValueSatisfying(shipment -> {
            assertThat(shipment.status()).isEqualTo(ShipmentStatus.CREATED);
            assertThat(shipment.waveId()).isNull();
        });
        assertThat(count("outbound_picking_works")).isZero();
        assertThat(count("outbound_pick_tasks")).isZero();
        assertThat(unreleasedEventCount(shipmentId)).isOne();
        assertThat(jdbcTemplate.queryForMap(
                        "SELECT recorded_by, reason FROM outbound_shipment_records"
                                + " WHERE shipment_id = ? AND type = 'UNRELEASED'",
                        shipmentId))
                .containsEntry("recorded_by", STAFF_ID)
                .containsEntry("reason", "客戶要改地址");

        // 第一次放行的儲位結果晚到（新的 event ID）：出貨單已收回，不建立揀貨工作。
        emit(assigned(reserved, picks, firstWave));
        assertThat(count("outbound_picking_works")).isZero();

        release(shipmentId);
        emit(assigned(reserved, picks, firstWave));
        assertThat(count("outbound_picking_works")).as("重新放行後，第一次放行的結果仍然不算數").isZero();
        emit(assigned(reserved, picks));
        assertThat(count("outbound_picking_works")).isOne();
        assertThat(currentWaveOf(stockOperationId)).isNotEqualTo(firstWave);
    }

    @Test
    void unreleaseLosesToAPickThatStartedFirst() throws Exception {
        UUID stockOperationId = IdGenerator.nextId();
        var reserved = event(IdGenerator.nextId(), stockOperationId, IdGenerator.nextId());
        emit(reserved);
        UUID shipmentId = shipmentIdOf(stockOperationId);
        release(shipmentId);
        emit(assigned(reserved));
        UUID pickingWorkId = jdbcTemplate.queryForObject("SELECT id FROM outbound_picking_works", UUID.class);

        loseWithStaleShipment(
                shipmentId,
                () -> unreleaseShipmentUsecase.execute(unreleaseCommand(shipmentId)),
                () -> startPickingWorkUsecase.handle(
                        new StartPickingWorkCommand(pickingWorkId, null, PostgreSQLTestConfiguration.NOW)),
                ApplicationConflictException.class);

        assertThat(shipmentStore.findById(shipmentId))
                .hasValueSatisfying(shipment -> assertThat(shipment.status()).isEqualTo(ShipmentStatus.PICKING));
        assertThat(count("outbound_picking_works")).isOne();
        assertThat(unreleasedEventCount(shipmentId)).isZero();
        // 之後再收回，得到的是「已經開始揀」的明確拒絕。
        assertThatThrownBy(() -> unreleaseShipmentUsecase.execute(unreleaseCommand(shipmentId)))
                .isInstanceOf(DomainConflictException.class);
    }

    @Test
    void aPickCannotStartOnAShipmentThatWasJustUnreleased() throws Exception {
        UUID stockOperationId = IdGenerator.nextId();
        var reserved = event(IdGenerator.nextId(), stockOperationId, IdGenerator.nextId());
        emit(reserved);
        UUID shipmentId = shipmentIdOf(stockOperationId);
        release(shipmentId);
        emit(assigned(reserved));
        UUID pickingWorkId = jdbcTemplate.queryForObject("SELECT id FROM outbound_picking_works", UUID.class);
        var start = new StartPickingWorkCommand(pickingWorkId, null, PostgreSQLTestConfiguration.NOW);

        // 揀貨工作已被收回刪掉，那一次開始揀貨找不到工作而整筆撤回。
        loseWithStaleShipment(
                shipmentId,
                () -> startPickingWorkUsecase.handle(start),
                () -> unreleaseShipmentUsecase.execute(unreleaseCommand(shipmentId)),
                IllegalStateException.class);

        assertThat(shipmentStore.findById(shipmentId))
                .hasValueSatisfying(shipment -> assertThat(shipment.status()).isEqualTo(ShipmentStatus.CREATED));
        assertThat(count("outbound_picking_works")).isZero();
        assertThat(unreleasedEventCount(shipmentId)).isOne();
        assertThatThrownBy(() -> startPickingWorkUsecase.handle(start)).hasMessageContaining("PickingWork not found");
    }

    @Test
    void keepsBusinessIdempotencyWhenTheSamePickingIsRepublishedWithANewEventId() {
        UUID stockOperationId = IdGenerator.nextId();
        UUID orderId = IdGenerator.nextId();
        UUID firstEventId = IdGenerator.nextId();
        UUID secondEventId = IdGenerator.nextId();
        var first = event(firstEventId, stockOperationId, orderId);

        emit(first);
        emit(copyWithEventId(first, secondEventId));

        assertThat(inboxCount(firstEventId)).isOne();
        assertThat(inboxCount(secondEventId)).isOne();
        assertThat(count("outbound_shipments")).isOne();
        assertThat(shipmentStore.findByOrderId(orderId)).hasSize(1);
    }

    @Test
    void recoversADueShipmentFromPersistenceAndCompletesTheSimulatedWarehouseFlowOnce() {
        UUID stockOperationId = IdGenerator.nextId();
        UUID orderId = IdGenerator.nextId();
        var reserved = event(IdGenerator.nextId(), stockOperationId, orderId);
        emit(reserved);
        UUID shipmentId = shipmentIdOf(stockOperationId);
        processDueShipmentsInteractor.execute();
        processDueShipmentsInteractor.execute();
        processOpenPickingWorksInteractor.execute();
        assertThat(shipmentStore.findById(shipmentId))
                .hasValueSatisfying(shipment -> assertThat(shipment.status()).isEqualTo(ShipmentStatus.RELEASED));

        emit(assigned(reserved));
        processOpenPickingWorksInteractor.execute();
        processOpenPickingWorksInteractor.execute();

        assertThat(shipmentStore.findById(shipmentId)).hasValueSatisfying(shipment -> {
            assertThat(shipment.status()).isEqualTo(ShipmentStatus.HANDED_OVER_TO_CARRIER);
            assertThat(pickingWorkStore.findByShipmentId(shipment.id()))
                    .hasValueSatisfying(work -> assertThat(work.pickTasks())
                            .isNotEmpty()
                            .allMatch(task -> task.status() == PickTaskStatus.PICKED));
        });
        assertThat(jdbcTemplate.queryForList(
                        "SELECT type FROM event_outbox WHERE aggregateid = ?", String.class, shipmentId.toString()))
                .containsExactlyInAnyOrder(
                        ShipmentReleasedIntegrationEvent.EVENT_TYPE, ShipmentHandedOverIntegrationEvent.EVENT_TYPE);
    }

    @Test
    void commitsCompletedCancellationMetadataAndItsCanonicalOutboxEventOnce() {
        UUID stockOperationId = IdGenerator.nextId();
        UUID orderId = IdGenerator.nextId();
        UUID requestId = IdGenerator.nextId();
        Instant requestedAt = Instant.parse("2026-08-12T09:00:00Z");
        String reason = "Customer changed mind";
        emit(event(IdGenerator.nextId(), stockOperationId, orderId));
        UUID shipmentId = shipmentStore
                .findByStockOperationId(stockOperationId)
                .orElseThrow()
                .id();

        CancelShipmentStatus first =
                cancelShipmentUsecase.handle(new CancelShipmentCommand(requestId, shipmentId, requestedAt, reason));
        CancelShipmentStatus retry =
                cancelShipmentUsecase.handle(new CancelShipmentCommand(requestId, shipmentId, requestedAt, reason));

        assertThat(first).isEqualTo(CancelShipmentStatus.ACCEPTED);
        assertThat(retry).isEqualTo(CancelShipmentStatus.ALREADY_ACCEPTED);
        assertThat(shipmentStore.findById(shipmentId)).hasValueSatisfying(shipment -> {
            assertThat(shipment.status()).isEqualTo(ShipmentStatus.CANCELLED);
            assertThat(shipment.cancellationStateValue()).contains(ShipmentCancellationState.COMPLETED);
            assertThat(shipment.cancellationRequestId()).isEqualTo(requestId);
            assertThat(shipment.cancellationRequestedAt()).isEqualTo(requestedAt);
            assertThat(shipment.cancellationReason()).isEqualTo(reason);
            assertThat(shipment.cancelledAt()).isAfter(requestedAt);
        });
        assertThat(jdbcTemplate.queryForMap("""
                        SELECT type, route, partition_key,
                               payload ->> 'shipmentId' AS shipment_id,
                               payload ->> 'stockOperationId' AS stock_operation_id,
                               payload ->> 'orderId' AS order_id,
                               payload ->> 'cancellationRequestId' AS cancellation_request_id,
                               payload ->> 'cancellationRequestedAt' AS cancellation_requested_at,
                               payload ->> 'cancellationReason' AS cancellation_reason,
                               payload ->> 'cancelledAt' AS cancelled_at
                        FROM event_outbox
                        WHERE aggregateid = ?
                        """, shipmentId.toString()))
                .containsEntry("type", ShipmentCancelledIntegrationEvent.EVENT_TYPE)
                .containsEntry("route", OutboundEventDestinations.SHIPMENT_EVENTS)
                .containsEntry("partition_key", orderId.toString())
                .containsEntry("shipment_id", shipmentId.toString())
                .containsEntry("stock_operation_id", stockOperationId.toString())
                .containsEntry("order_id", orderId.toString())
                .containsEntry("cancellation_request_id", requestId.toString())
                .containsEntry("cancellation_requested_at", requestedAt.toString())
                .containsEntry("cancellation_reason", reason)
                .containsKey("cancelled_at");
    }

    @Test
    void rollsBackCancellationAndOutboxTogether() {
        UUID shipmentId = createShipment();
        var command = cancellationCommand(shipmentId);
        var transaction = new TransactionTemplate(transactionManager);

        transaction.executeWithoutResult(status -> {
            assertThat(cancelShipmentUsecase.handle(command)).isEqualTo(CancelShipmentStatus.ACCEPTED);
            assertThat(cancellationEventCount(shipmentId)).isOne();
            status.setRollbackOnly();
        });

        assertThat(shipmentStore.findById(shipmentId)).hasValueSatisfying(shipment -> {
            assertThat(shipment.status()).isEqualTo(ShipmentStatus.CREATED);
            assertThat(shipment.cancellationStateValue()).isEmpty();
        });
        assertThat(cancellationEventCount(shipmentId)).isZero();
        assertThat(cancelShipmentUsecase.handle(command)).isEqualTo(CancelShipmentStatus.ACCEPTED);
        assertThat(cancelShipmentUsecase.handle(command)).isEqualTo(CancelShipmentStatus.ALREADY_ACCEPTED);
        assertThat(cancellationEventCount(shipmentId)).isOne();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void concurrentCancellationAndHandoverCommitOnlyOneOutcome(boolean cancellationWins) throws Exception {
        UUID stockOperationId = IdGenerator.nextId();
        var reserved = event(IdGenerator.nextId(), stockOperationId, IdGenerator.nextId());
        emit(reserved);
        UUID shipmentId = shipmentIdOf(stockOperationId);
        release(shipmentId);
        emit(assigned(reserved));
        var cancellation = cancellationCommand(shipmentId);
        var handover = new SimulatePickingToHandoverCommand(shipmentId, PostgreSQLTestConfiguration.NOW);
        var staleRead = new CountDownLatch(1);
        var winnerCommitted = new CountDownLatch(1);

        try (var executor = Executors.newSingleThreadExecutor()) {
            var loser = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(tx -> {
                // Hold the original managed entity while the competing transaction commits a newer version.
                assertThat(shipmentStore.findById(shipmentId)).isPresent();
                assertThat(pickingWorkStore.findByShipmentId(shipmentId)).isPresent();
                staleRead.countDown();
                try {
                    assertThat(winnerCommitted.await(10, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
                if (cancellationWins) {
                    simulatePickingToHandover.handle(handover);
                } else {
                    cancelShipmentUsecase.handle(cancellation);
                }
            }));
            try {
                assertThat(staleRead.await(10, TimeUnit.SECONDS)).isTrue();
                if (cancellationWins) {
                    assertThat(cancelShipmentUsecase.handle(cancellation)).isEqualTo(CancelShipmentStatus.ACCEPTED);
                } else {
                    assertThat(simulatePickingToHandover.handle(handover)).isTrue();
                }
            } finally {
                winnerCommitted.countDown();
            }
            if (cancellationWins) {
                assertThatThrownBy(() -> loser.get(10, TimeUnit.SECONDS))
                        .hasCauseInstanceOf(OptimisticLockingFailureException.class);
            } else {
                // Dispatch already reflects handover and rejects cancellation before the stale Shipment is flushed.
                assertThatThrownBy(() -> loser.get(10, TimeUnit.SECONDS))
                        .hasCauseInstanceOf(IllegalStateException.class)
                        .hasRootCauseMessage("A handed-over ShipmentDispatch cannot be cancelled");
            }
        }

        assertThat(shipmentStore.findById(shipmentId))
                .hasValueSatisfying(shipment -> assertThat(shipment.status())
                        .isEqualTo(
                                cancellationWins ? ShipmentStatus.CANCELLED : ShipmentStatus.HANDED_OVER_TO_CARRIER));
        assertThat(cancelShipmentUsecase.handle(cancellation))
                .isEqualTo(cancellationWins ? CancelShipmentStatus.ALREADY_ACCEPTED : CancelShipmentStatus.REJECTED);
        assertThat(jdbcTemplate.queryForList(
                        "SELECT type FROM event_outbox WHERE aggregateid = ? AND type <> ?",
                        String.class,
                        shipmentId.toString(),
                        ShipmentReleasedIntegrationEvent.EVENT_TYPE))
                .containsExactly(
                        cancellationWins
                                ? ShipmentCancelledIntegrationEvent.EVENT_TYPE
                                : ShipmentHandedOverIntegrationEvent.EVENT_TYPE);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void cancellationNeverMixesWithAConcurrentRelease(boolean cancellationWins) throws Exception {
        UUID shipmentId = createShipment();
        var cancellation = cancellationCommand(shipmentId);

        loseWithStaleShipment(
                shipmentId,
                cancellationWins ? () -> release(shipmentId) : () -> cancelShipmentUsecase.handle(cancellation),
                cancellationWins ? () -> cancelShipmentUsecase.handle(cancellation) : () -> release(shipmentId));

        assertThat(cancelShipmentUsecase.handle(cancellation))
                .isEqualTo(cancellationWins ? CancelShipmentStatus.ALREADY_ACCEPTED : CancelShipmentStatus.ACCEPTED);
        assertThat(shipmentStore.findById(shipmentId))
                .hasValueSatisfying(shipment -> assertThat(shipment.status()).isEqualTo(ShipmentStatus.CANCELLED));
        assertThat(cancellationEventCount(shipmentId)).isOne();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void cancellationNeverLeavesPickingWorkOpen(boolean cancellationWins) throws Exception {
        UUID stockOperationId = IdGenerator.nextId();
        var reserved = event(IdGenerator.nextId(), stockOperationId, IdGenerator.nextId());
        emit(reserved);
        UUID shipmentId = shipmentIdOf(stockOperationId);
        release(shipmentId);
        var cancellation = cancellationCommand(shipmentId);
        var picking = new CreatePickingWorkCommand(
                stockOperationId,
                shipmentStore.findById(shipmentId).orElseThrow().waveId(),
                List.of(new CreatePickingWorkCommand.Pick(
                        reserved.getMoves().getFirst().orderLineId(),
                        reserved.getMoves().getFirst().moveId(),
                        "SKU-1",
                        IdGenerator.nextId(),
                        3)));

        loseWithStaleShipment(
                shipmentId,
                cancellationWins
                        ? () -> createPickingWork.execute(picking)
                        : () -> cancelShipmentUsecase.handle(cancellation),
                cancellationWins
                        ? () -> cancelShipmentUsecase.handle(cancellation)
                        : () -> createPickingWork.execute(picking));

        cancelShipmentUsecase.handle(cancellation);
        createPickingWork.execute(picking);
        assertThat(shipmentStore.findById(shipmentId))
                .hasValueSatisfying(shipment -> assertThat(shipment.status()).isEqualTo(ShipmentStatus.CANCELLED));
        assertThat(pickingWorkStore.findShipmentIdsWithOpenWork(10)).isEmpty();
    }

    /** 輸的一方先讀到舊的出貨單，等贏的一方提交後才動手；必須失敗並整筆撤回。 */
    private void loseWithStaleShipment(UUID shipmentId, Runnable loserAction, Runnable winnerAction) throws Exception {
        loseWithStaleShipment(shipmentId, loserAction, winnerAction, OptimisticLockingFailureException.class);
    }

    private void loseWithStaleShipment(
            UUID shipmentId, Runnable loserAction, Runnable winnerAction, Class<? extends Throwable> failure)
            throws Exception {
        var staleRead = new CountDownLatch(1);
        var winnerCommitted = new CountDownLatch(1);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var loser = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(tx -> {
                assertThat(shipmentStore.findById(shipmentId)).isPresent();
                staleRead.countDown();
                try {
                    assertThat(winnerCommitted.await(10, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
                loserAction.run();
            }));
            try {
                assertThat(staleRead.await(10, TimeUnit.SECONDS)).isTrue();
                winnerAction.run();
            } finally {
                winnerCommitted.countDown();
            }
            assertThatThrownBy(() -> loser.get(10, TimeUnit.SECONDS)).hasCauseInstanceOf(failure);
        }
    }

    private void release(UUID shipmentId) {
        assertThat(simulateWaveRelease.handle(
                        new SimulateWaveReleaseCommand(shipmentId, PostgreSQLTestConfiguration.NOW)))
                .isTrue();
    }

    private UUID shipmentIdOf(UUID stockOperationId) {
        return shipmentStore
                .findByStockOperationId(stockOperationId)
                .orElseThrow()
                .id();
    }

    private UUID createShipment() {
        UUID stockOperationId = IdGenerator.nextId();
        emit(event(IdGenerator.nextId(), stockOperationId, IdGenerator.nextId()));
        return shipmentStore
                .findByStockOperationId(stockOperationId)
                .orElseThrow()
                .id();
    }

    private CancelShipmentCommand cancellationCommand(UUID shipmentId) {
        return new CancelShipmentCommand(
                IdGenerator.nextId(), shipmentId, PostgreSQLTestConfiguration.NOW, "Customer changed mind");
    }

    private int cancellationEventCount(UUID shipmentId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM event_outbox WHERE aggregateid = ? AND type = ?",
                Integer.class,
                shipmentId.toString(),
                ShipmentCancelledIntegrationEvent.EVENT_TYPE);
    }

    private void emit(OrderStockReservedIntegrationEvent event) {
        emit(event, event.getOrderId());
    }

    private void emit(OrderAllocationCommittedIntegrationEvent event) {
        emit(event, event.getOrderId());
    }

    private void emit(OrderStockReservationLostIntegrationEvent event) {
        emit(event, event.getOrderId());
    }

    private void emit(IntegrationEvent event, UUID orderId) {
        transport.emit(
                OutboundEventSubscriptions.FULFILLMENT_HANDOFF,
                InventoryEventDestinations.ALLOCATION_EVENTS,
                message(event, orderId),
                1);
    }

    private Message message(IntegrationEvent event, UUID orderId) {
        return MessageBuilder.withPayload(serializer.serialize(event))
                .withId(event.getEventId())
                .withType(event.eventType())
                .withPartitionId(orderId.toString())
                .withMessageDate(PostgreSQLTestConfiguration.NOW)
                .withHeader(EventMessageHeaders.EVENT_TYPE, event.eventType())
                .withHeader(EventMessageHeaders.EVENT_AGGREGATE_TYPE, "Order")
                .withHeader(EventMessageHeaders.EVENT_AGGREGATE_ID, orderId.toString())
                .withHeader(EventMessageHeaders.EVENT_CONTRACT_VERSION, "1")
                .build();
    }

    private OrderStockReservedIntegrationEvent event(UUID eventId, UUID stockOperationId, UUID orderId) {
        return event(eventId, stockOperationId, orderId, 3);
    }

    private OrderStockReservedIntegrationEvent event(UUID eventId, UUID stockOperationId, UUID orderId, int quantity) {
        return new OrderStockReservedIntegrationEvent(
                eventId,
                stockOperationId,
                orderId,
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                List.of(new OrderStockReservedIntegrationEvent.ReservedMove(
                        IdGenerator.nextId(), IdGenerator.nextId(), "SKU-1", quantity)),
                Instant.parse("2026-08-12T08:00:00Z"),
                80,
                Instant.parse("2026-08-11T01:00:00Z"));
    }

    private OrderAllocationCommittedIntegrationEvent assigned(OrderStockReservedIntegrationEvent reserved) {
        return assigned(
                reserved,
                List.of(new OrderAllocationCommittedIntegrationEvent.BatchPick(
                        IdGenerator.nextId(),
                        IdGenerator.nextId(),
                        reserved.getMoves().getFirst().quantity())));
    }

    /** Inventory 帶回的放行識別碼，預設是出貨單當下的波次。 */
    private OrderAllocationCommittedIntegrationEvent assigned(
            OrderStockReservedIntegrationEvent reserved,
            List<OrderAllocationCommittedIntegrationEvent.BatchPick> picks) {
        return assigned(reserved, picks, currentWaveOf(reserved.getStockOperationId()));
    }

    private OrderAllocationCommittedIntegrationEvent assigned(
            OrderStockReservedIntegrationEvent reserved,
            List<OrderAllocationCommittedIntegrationEvent.BatchPick> picks,
            UUID releaseId) {
        var move = reserved.getMoves().getFirst();
        return new OrderAllocationCommittedIntegrationEvent(
                IdGenerator.nextId(),
                reserved.getStockOperationId(),
                reserved.getOrderId(),
                reserved.getOwnerId(),
                reserved.getFacilityId(),
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                List.of(new OrderAllocationCommittedIntegrationEvent.AssignedMove(
                        move.orderLineId(), move.moveId(), move.skuCode(), move.quantity(), picks)),
                reserved.getDispatchBy(),
                reserved.getReleasePriority(),
                PostgreSQLTestConfiguration.NOW,
                releaseId);
    }

    private UUID currentWaveOf(UUID stockOperationId) {
        return shipmentStore
                .findByStockOperationId(stockOperationId)
                .orElseThrow()
                .waveId();
    }

    private UnreleaseShipmentCommand unreleaseCommand(UUID shipmentId) {
        return new UnreleaseShipmentCommand(
                shipmentId, AccessibleOwners.all(), STAFF_ID, "客戶要改地址", PostgreSQLTestConfiguration.NOW);
    }

    private int unreleasedEventCount(UUID shipmentId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM event_outbox WHERE aggregateid = ? AND type = ?",
                Integer.class,
                shipmentId.toString(),
                ShipmentUnreleasedIntegrationEvent.EVENT_TYPE);
    }

    private OrderStockReservedIntegrationEvent copyWithEventId(OrderStockReservedIntegrationEvent event, UUID eventId) {
        return new OrderStockReservedIntegrationEvent(
                eventId,
                event.getStockOperationId(),
                event.getOrderId(),
                event.getOwnerId(),
                event.getFacilityId(),
                event.getMoves(),
                event.getDispatchBy(),
                event.getReleasePriority(),
                event.getReservedAt());
    }

    private int inboxCount(UUID eventId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM event_inbox WHERE subscriber_id = ? AND event_id = ?",
                Integer.class,
                OutboundEventSubscriptions.FULFILLMENT_HANDOFF,
                eventId);
    }

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
