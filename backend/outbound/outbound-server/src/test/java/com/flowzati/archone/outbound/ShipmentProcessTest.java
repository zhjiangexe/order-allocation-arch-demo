package com.flowzati.archone.outbound;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.flowzati.archone.contracts.outbound.v1.ShipmentCancelledIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentHandedOverIntegrationEvent;
import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.ApplicationRuleViolationException;
import com.flowzati.archone.foundation.error.BusinessAccessDeniedException;
import com.flowzati.archone.foundation.error.DomainConflictException;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.messaging.events.IntegrationEventPublication;
import com.flowzati.archone.outbound.dispatch.application.invocation.HandOverShipmentCommand;
import com.flowzati.archone.outbound.dispatch.application.invocation.PackShipmentCommand;
import com.flowzati.archone.outbound.dispatch.application.invocation.StageShipmentCommand;
import com.flowzati.archone.outbound.dispatch.application.usecase.HandOverShipmentUsecase;
import com.flowzati.archone.outbound.dispatch.application.usecase.PackShipmentUsecase;
import com.flowzati.archone.outbound.dispatch.application.usecase.StageShipmentUsecase;
import com.flowzati.archone.outbound.dispatch.domain.enums.ShipmentDispatchStatus;
import com.flowzati.archone.outbound.dispatch.infrastructure.messaging.ShipmentHandedOverIntegrationEventAdapter;
import com.flowzati.archone.outbound.picking.application.invocation.ConfirmPickCommand;
import com.flowzati.archone.outbound.picking.application.invocation.StartPickingWorkCommand;
import com.flowzati.archone.outbound.picking.application.result.PickTaskView;
import com.flowzati.archone.outbound.picking.application.usecase.ConfirmPickUsecase;
import com.flowzati.archone.outbound.picking.application.usecase.StartPickingWorkUsecase;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.picking.domain.entity.PickTask;
import com.flowzati.archone.outbound.picking.domain.enums.PickTaskStatus;
import com.flowzati.archone.outbound.picking.domain.enums.PickingErrorCode;
import com.flowzati.archone.outbound.picking.domain.enums.PickingWorkStatus;
import com.flowzati.archone.outbound.process.application.enums.PickingProcessErrorCode;
import com.flowzati.archone.outbound.process.application.invocation.ConfirmScannedPickCommand;
import com.flowzati.archone.outbound.process.application.invocation.CreatePickingWorkCommand;
import com.flowzati.archone.outbound.process.application.invocation.GetCurrentPickingWorkQuery;
import com.flowzati.archone.outbound.process.application.invocation.StartNextPickingWorkCommand;
import com.flowzati.archone.outbound.process.application.invocation.TakeOverPickingWorkCommand;
import com.flowzati.archone.outbound.process.application.invocation.UnreleaseShipmentCommand;
import com.flowzati.archone.outbound.process.application.result.PickingWorkView;
import com.flowzati.archone.outbound.process.application.service.PickingWorkViewService;
import com.flowzati.archone.outbound.process.application.store.PickingQueueStore;
import com.flowzati.archone.outbound.process.application.usecase.ConfirmScannedPickUsecase;
import com.flowzati.archone.outbound.process.application.usecase.CreatePickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.GetCurrentPickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.StartNextPickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.TakeOverPickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.UnreleaseShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentReleased;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentUnreleased;
import com.flowzati.archone.outbound.shipment.application.invocation.CancelShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.CompleteShipmentCancellationCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.CreateShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.ExpediteShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.HoldShipmentForStockCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.MovementLine;
import com.flowzati.archone.outbound.shipment.application.result.CreateShipmentResult;
import com.flowzati.archone.outbound.shipment.application.result.ShipmentOrderSource;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.application.usecase.CancelShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.CompleteShipmentCancellationUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.CreateShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.ExpediteShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.HoldShipmentForStockUsecase;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.CancelShipmentStatus;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentCancellationState;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentErrorCode;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentLine;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import com.flowzati.archone.outbound.shipment.infrastructure.messaging.ShipmentCancelledIntegrationEventAdapter;
import com.flowzati.archone.outbound.testsupport.InMemoryPickingWorkStore;
import com.flowzati.archone.outbound.testsupport.InMemoryShipmentDispatchStore;
import com.flowzati.archone.outbound.testsupport.InMemoryShipmentRecordStore;
import com.flowzati.archone.outbound.testsupport.SynchronousOutboundDomainEvents;
import com.flowzati.archone.outbound.wave.application.enums.WaveApplicationErrorCode;
import com.flowzati.archone.outbound.wave.application.invocation.ReleaseWaveCommand;
import com.flowzati.archone.outbound.wave.application.result.ReleaseWaveResult;
import com.flowzati.archone.outbound.wave.application.store.WaveStore;
import com.flowzati.archone.outbound.wave.application.usecase.ReleaseWaveUsecase;
import com.flowzati.archone.outbound.wave.domain.aggregate.Wave;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ShipmentProcessTest {

    private static final Instant T0 = Instant.parse("2026-08-06T01:00:00Z");
    private static final UUID OWNER_ID = new UUID(0, 10);
    private static final UUID FACILITY_ID = new UUID(0, 20);
    private static final UUID STAFF_ID = new UUID(0, 30);
    private static final UUID ANN = new UUID(0, 31);
    private static final UUID BEN = new UUID(0, 32);
    private static final UUID CAT = new UUID(0, 33);

    private final AtomicLong sequence = new AtomicLong(100);
    private final InMemoryShipmentStore shipmentRepository = new InMemoryShipmentStore();
    private final InMemoryShipmentRecordStore records = new InMemoryShipmentRecordStore();
    private final InMemoryWaveStore waveRepository = new InMemoryWaveStore();
    private final InMemoryPickingWorkStore pickingWorkStore = new InMemoryPickingWorkStore();
    private final InMemoryShipmentDispatchStore shipmentDispatchStore = new InMemoryShipmentDispatchStore();
    private final List<IntegrationEventPublication> publications = new ArrayList<>();
    private final List<ShipmentReleased> released = new ArrayList<>();
    private final List<ShipmentUnreleased> unreleased = new ArrayList<>();

    private CreateShipmentUsecase createShipment;
    private HoldShipmentForStockUsecase holdShipment;
    private CreatePickingWorkUsecase createPickingWork;
    private ReleaseWaveUsecase releaseWave;
    private UnreleaseShipmentUsecase unreleaseShipment;
    private ExpediteShipmentUsecase expediteShipment;
    private StartPickingWorkUsecase startPickingWork;
    private ConfirmPickUsecase confirmPick;
    private StartNextPickingWorkUsecase startNextPickingWork;
    private GetCurrentPickingWorkUsecase currentPickingWork;
    private ConfirmScannedPickUsecase confirmScannedPick;
    private TakeOverPickingWorkUsecase takeOverPickingWork;
    private PackShipmentUsecase packShipment;
    private StageShipmentUsecase stageShipment;
    private HandOverShipmentUsecase handOverShipment;
    private CancelShipmentUsecase cancelShipment;
    private CompleteShipmentCancellationUsecase completeShipmentCancellation;

    @BeforeEach
    void setUp() {
        createShipment = new CreateShipmentUsecase(
                shipmentRepository,
                records,
                orderId -> Optional.of(new ShipmentOrderSource("SO-" + orderId, DeliveryMethod.OWN_FLEET, null)));
        holdShipment = new HoldShipmentForStockUsecase(shipmentRepository);
        createPickingWork = new CreatePickingWorkUsecase(shipmentRepository, pickingWorkStore);
        var shipmentHandedOverPublisher = new ShipmentHandedOverIntegrationEventAdapter(publications::add);
        var shipmentCancelledPublisher = new ShipmentCancelledIntegrationEventAdapter(publications::add);
        var domainEvents = new SynchronousOutboundDomainEvents(
                shipmentRepository,
                records,
                pickingWorkStore,
                shipmentDispatchStore,
                released::add,
                shipmentHandedOverPublisher);
        releaseWave = new ReleaseWaveUsecase(waveRepository, shipmentRepository, domainEvents);
        unreleaseShipment =
                new UnreleaseShipmentUsecase(shipmentRepository, pickingWorkStore, records, unreleased::add);
        expediteShipment = new ExpediteShipmentUsecase(shipmentRepository, records);
        startPickingWork = new StartPickingWorkUsecase(pickingWorkStore, domainEvents);
        confirmPick = new ConfirmPickUsecase(pickingWorkStore, domainEvents);
        var pickingQueue = new InMemoryPickingQueueStore();
        var pickingWorkViews = new PickingWorkViewService(pickingWorkStore, shipmentRepository);
        startNextPickingWork = new StartNextPickingWorkUsecase(pickingQueue, startPickingWork, pickingWorkViews);
        currentPickingWork = new GetCurrentPickingWorkUsecase(pickingQueue, pickingWorkViews);
        confirmScannedPick =
                new ConfirmScannedPickUsecase(pickingWorkStore, shipmentRepository, confirmPick, pickingWorkViews);
        takeOverPickingWork =
                new TakeOverPickingWorkUsecase(pickingWorkStore, shipmentRepository, pickingQueue, records);
        packShipment = new PackShipmentUsecase(shipmentRepository, shipmentDispatchStore, domainEvents);
        stageShipment = new StageShipmentUsecase(shipmentDispatchStore, domainEvents);
        handOverShipment = new HandOverShipmentUsecase(shipmentDispatchStore, domainEvents);
        cancelShipment = new CancelShipmentUsecase(
                shipmentRepository, records, shipmentCancelledPublisher, domainEvents, fixedClock());
        completeShipmentCancellation = new CompleteShipmentCancellationUsecase(
                shipmentRepository, records, shipmentCancelledPublisher, domainEvents);
    }

    @Test
    void recordsTheOwnersOrderNumberWhenTheShipmentIsCreated() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));

        assertThat(shipment.externalOrderNo()).isEqualTo("SO-" + shipment.orderId());
    }

    @Test
    void doesNotCreateAShipmentForAnOrderItCannotRead() {
        var withoutOrders = new CreateShipmentUsecase(shipmentRepository, records, orderId -> Optional.empty());
        CreateShipmentCommand command = createShipmentCommand(nextId(), nextId(), 70, T0.plusSeconds(3_600));

        assertThatThrownBy(() -> withoutOrders.handle(command))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(command.orderId().toString());
        assertThat(shipmentRepository.findByStockOperationId(command.stockOperationId()))
                .isEmpty();
    }

    @Test
    void createsPickingWorkOnlyAfterReleaseAndLocationAssignment() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CREATED);
        assertThat(released).isEmpty();

        Wave wave = release(shipment);

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.RELEASED);
        assertThat(shipment.waveId()).isEqualTo(wave.id());
        assertThat(released)
                .containsExactly(new ShipmentReleased(
                        shipment.id(), shipment.stockOperationId(), shipment.orderId(), wave.id(), T0.plusSeconds(10)));
        assertThat(pickingWorkStore.findByShipmentId(shipment.id())).isEmpty();

        createPickingWork.execute(pickingWorkCommand(shipment));

        assertThat(pickingWork(shipment).pickTasks()).hasSize(2);
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.RELEASED);
    }

    @Test
    void releasesSeveralShipmentsAsOneWaveAndRecordsWhoDidIt() {
        Shipment first = createTwoLineShipment(70, T0.plusSeconds(3_600));
        Shipment second = createTwoLineShipment(70, T0.plusSeconds(3_600));
        Shipment third = createTwoLineShipment(70, T0.plusSeconds(3_600));

        Wave wave = release(first, second, third);

        assertThat(wave.shipmentIds()).containsExactly(first.id(), second.id(), third.id());
        assertThat(wave.releasedBy()).isEqualTo(STAFF_ID);
        assertThat(wave.releasedAt()).isEqualTo(T0.plusSeconds(10));
        assertThat(List.of(first, second, third)).allSatisfy(shipment -> {
            assertThat(shipment.status()).isEqualTo(ShipmentStatus.RELEASED);
            assertThat(shipment.waveId()).isEqualTo(wave.id());
        });
        assertThat(records.all())
                .filteredOn(saved -> saved.type() == ShipmentRecordType.RELEASED)
                .containsExactly(
                        ShipmentRecord.by(first.id(), ShipmentRecordType.RELEASED, STAFF_ID),
                        ShipmentRecord.by(second.id(), ShipmentRecordType.RELEASED, STAFF_ID),
                        ShipmentRecord.by(third.id(), ShipmentRecordType.RELEASED, STAFF_ID));
        assertThat(waveRepository.waves).hasSize(1);
    }

    @Test
    void skipsSelectedShipmentsThatAreNoLongerWaitingForRelease() {
        Shipment cancelled = createTwoLineShipment(70, T0.plusSeconds(3_600));
        Shipment waiting = createTwoLineShipment(70, T0.plusSeconds(3_600));
        cancelShipment.handle(
                new CancelShipmentCommand(nextId(), cancelled.id(), T0.plusSeconds(8), "customer request"));

        ReleaseWaveResult result = releaseWave.handle(releaseCommand(nextId(), cancelled, waiting));

        assertThat(result.releasedShipmentIds()).containsExactly(waiting.id());
        assertThat(result.skippedShipmentIds()).containsExactly(cancelled.id());
        assertThat(cancelled.status()).isEqualTo(ShipmentStatus.CANCELLED);
        assertThat(released).extracting(ShipmentReleased::shipmentId).containsExactly(waiting.id());
    }

    @Test
    void rejectsAShipmentThatDoesNotMatchTheRecordedSelection() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));

        assertThatThrownBy(() -> releaseWave.handle(new ReleaseWaveCommand(
                        nextId(),
                        FACILITY_ID,
                        null,
                        T0.plusSeconds(1_800),
                        List.of(shipment.id()),
                        T0.plusSeconds(10),
                        STAFF_ID)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not match the release selection");
        assertThatThrownBy(() -> releaseWave.handle(new ReleaseWaveCommand(
                        nextId(), new UUID(0, 21), null, null, List.of(shipment.id()), T0.plusSeconds(10), STAFF_ID)))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CREATED);
        assertThat(waveRepository.waves).isEmpty();
    }

    @Test
    void createsOnePickTaskPerLocation() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        release(shipment);
        ShipmentLine first = shipment.lines().getFirst();
        ShipmentLine second = shipment.lines().getLast();

        createPickingWork.execute(new CreatePickingWorkCommand(
                shipment.stockOperationId(),
                shipment.waveId(),
                List.of(pick(first, 1), pick(first, 2), pick(second, 2))));

        assertThat(pickingWork(shipment).pickTasks())
                .extracting(task -> task.requestedQuantity())
                .containsExactly(1, 2, 2);
    }

    @Test
    void createsOnePickTaskPerExpiryDateInTheSameLocation() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        release(shipment);
        ShipmentLine first = shipment.lines().getFirst();
        ShipmentLine second = shipment.lines().getLast();
        UUID shelf = nextId();
        LocalDate march = LocalDate.of(2027, 3, 1);
        LocalDate june = LocalDate.of(2027, 6, 1);

        createPickingWork.execute(new CreatePickingWorkCommand(
                shipment.stockOperationId(),
                shipment.waveId(),
                List.of(
                        new CreatePickingWorkCommand.Pick(
                                first.orderLineId(), first.moveId(), first.skuCode(), shelf, 1, march, true),
                        new CreatePickingWorkCommand.Pick(
                                first.orderLineId(), first.moveId(), first.skuCode(), shelf, 2, june, true),
                        pick(second, 2))));

        assertThat(pickingWork(shipment).pickTasks())
                .extracting(
                        task -> task.sourceLocationId().equals(shelf),
                        task -> task.requestedQuantity(),
                        task -> task.expiryDate(),
                        task -> task.mixedExpiry())
                .containsExactly(tuple(true, 1, march, true), tuple(true, 2, june, true), tuple(false, 2, null, false));
        assertThatThrownBy(() -> new CreatePickingWorkCommand(
                        shipment.stockOperationId(),
                        shipment.waveId(),
                        List.of(
                                new CreatePickingWorkCommand.Pick(
                                        first.orderLineId(), first.moveId(), first.skuCode(), shelf, 1, march, true),
                                new CreatePickingWorkCommand.Pick(
                                        first.orderLineId(), first.moveId(), first.skuCode(), shelf, 2, march, true))))
                .as("同一筆搬運在同一個儲位、同一個效期只會有一筆")
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsPicksThatDoNotCoverTheShipment() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        release(shipment);

        assertThatThrownBy(() -> createPickingWork.execute(new CreatePickingWorkCommand(
                        shipment.stockOperationId(),
                        shipment.waveId(),
                        List.of(pick(shipment.lines().getFirst(), 3)))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("do not cover");
        assertThat(pickingWorkStore.findByShipmentId(shipment.id())).isEmpty();
    }

    @Test
    void waitsForStockAndIsReleasedAgainAfterStockIsReservedAgain() {
        CreateShipmentCommand command = createShipmentCommand(nextId(), nextId(), 70, T0.plusSeconds(3_600));
        Shipment shipment = shipmentRepository
                .findById(createShipment.handle(command).shipmentId())
                .orElseThrow();
        Wave first = release(shipment);

        holdShipment.execute(new HoldShipmentForStockCommand(shipment.stockOperationId()));

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.WAITING_FOR_STOCK);
        assertThat(shipment.waveId()).isNull();
        assertNothingToRelease(shipment);

        createShipment.handle(new CreateShipmentCommand(
                nextId(),
                command.stockOperationId(),
                command.orderId(),
                command.ownerId(),
                command.facilityId(),
                command.lines(),
                command.dispatchBy(),
                command.releasePriority(),
                T0.plusSeconds(60)));

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CREATED);
        assertThat(shipment.createdAt()).isEqualTo(command.createdAt());
        Wave second = releaseWithLocations(shipment);
        assertThat(second.id()).isNotEqualTo(first.id());
        assertThat(shipment.waveId()).isEqualTo(second.id());
        assertThat(pickingWork(shipment).pickTasks()).hasSize(2);
        // 第一次放行的紀錄不會被改寫。
        assertThat(waveRepository.findById(first.id())).contains(first);
    }

    @Test
    void unreleasesOneShipmentWithoutTouchingTheOthersInItsWave() {
        Shipment first = createTwoLineShipment(70, T0.plusSeconds(3_600));
        Shipment second = createTwoLineShipment(70, T0.plusSeconds(3_600));
        Shipment third = createTwoLineShipment(70, T0.plusSeconds(3_600));
        Wave wave = releaseWithLocations(first, second, third);

        boolean changed = unreleaseShipment.execute(unreleaseCommand(second, "客戶要改地址"));

        assertThat(changed).isTrue();
        assertThat(second.status()).isEqualTo(ShipmentStatus.CREATED);
        assertThat(second.waveId()).isNull();
        assertThat(pickingWorkStore.findByShipmentId(second.id())).isEmpty();
        assertThat(unreleased)
                .containsExactly(new ShipmentUnreleased(
                        second.id(), second.stockOperationId(), second.orderId(), wave.id(), T0.plusSeconds(15)));
        assertThat(records.all())
                .filteredOn(saved -> saved.type() == ShipmentRecordType.UNRELEASED)
                .containsExactly(
                        ShipmentRecord.withReason(second.id(), ShipmentRecordType.UNRELEASED, STAFF_ID, "客戶要改地址"));
        assertThat(List.of(first, third)).allSatisfy(shipment -> {
            assertThat(shipment.status()).isEqualTo(ShipmentStatus.RELEASED);
            assertThat(shipment.waveId()).isEqualTo(wave.id());
            assertThat(pickingWork(shipment).pickTasks()).hasSize(2);
        });
        // 波次是放行當時的紀錄，收回不會改它。
        assertThat(wave.shipmentIds()).containsExactly(first.id(), second.id(), third.id());

        // 重送不會多一筆紀錄，也不會再通知一次。
        assertThat(unreleaseShipment.execute(unreleaseCommand(second, "客戶要改地址")))
                .isFalse();
        assertThat(unreleased).hasSize(1);
        assertThat(records.typesOf(second.id()))
                .containsExactly(
                        ShipmentRecordType.CREATED, ShipmentRecordType.RELEASED, ShipmentRecordType.UNRELEASED);

        Wave again = releaseWithLocations(second);
        assertThat(second.status()).isEqualTo(ShipmentStatus.RELEASED);
        assertThat(second.waveId()).isEqualTo(again.id());
        assertThat(pickingWork(second).pickTasks()).hasSize(2);
    }

    @Test
    void ignoresLocationsDecidedForAReleaseThatWasUnreleased() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        Wave first = release(shipment);
        CreatePickingWorkCommand lateAnswer = pickingWorkCommand(shipment);
        unreleaseShipment.execute(unreleaseCommand(shipment, "先不出"));

        createPickingWork.execute(lateAnswer);
        assertThat(pickingWorkStore.findByShipmentId(shipment.id())).isEmpty();

        Wave second = release(shipment);
        createPickingWork.execute(lateAnswer);
        assertThat(lateAnswer.waveId()).isEqualTo(first.id());
        assertThat(pickingWorkStore.findByShipmentId(shipment.id()))
                .as("第一次放行的儲位已被拿掉，不能拿來建立第二次放行的揀貨工作")
                .isEmpty();

        createPickingWork.execute(pickingWorkCommand(shipment));
        assertThat(shipment.waveId()).isEqualTo(second.id());
        assertThat(pickingWork(shipment).pickTasks()).hasSize(2);
    }

    @Test
    void rejectsUnreleaseOncePickingHasStarted() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        Wave wave = releaseWithLocations(shipment);
        var firstTask = pickingWork(shipment).pickTasks().getFirst();
        confirmPick.handle(pickCommand(firstTask, T0.plusSeconds(20)));

        assertThatThrownBy(() -> unreleaseShipment.execute(unreleaseCommand(shipment, "太晚了")))
                .isInstanceOfSatisfying(
                        DomainConflictException.class,
                        exception ->
                                assertThat(exception.errorCode()).isEqualTo(ShipmentErrorCode.NOT_AWAITING_PICKING));

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.PICKING);
        assertThat(shipment.waveId()).isEqualTo(wave.id());
        assertThat(pickingWorkStore.findByShipmentId(shipment.id())).isPresent();
        assertThat(unreleased).isEmpty();
        assertThat(records.typesOf(shipment.id())).doesNotContain(ShipmentRecordType.UNRELEASED);
    }

    @Test
    void doesNothingWhenUnreleasingAShipmentThatIsNotReleased() {
        Shipment waiting = createTwoLineShipment(70, T0.plusSeconds(3_600));
        Shipment shortOfStock = createTwoLineShipment(70, T0.plusSeconds(3_600));
        release(shortOfStock);
        holdShipment.execute(new HoldShipmentForStockCommand(shortOfStock.stockOperationId()));

        assertThat(unreleaseShipment.execute(unreleaseCommand(waiting, "還沒放行"))).isFalse();
        assertThat(unreleaseShipment.execute(unreleaseCommand(shortOfStock, "已在等貨")))
                .isFalse();

        assertThat(waiting.status()).isEqualTo(ShipmentStatus.CREATED);
        assertThat(shortOfStock.status()).isEqualTo(ShipmentStatus.WAITING_FOR_STOCK);
        assertThat(unreleased).isEmpty();
    }

    @Test
    void refusesToUnreleaseOrExpediteAnotherOwnersShipment() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        release(shipment);
        AccessibleOwners otherOwner = AccessibleOwners.only(Set.of(new UUID(0, 11)));

        assertThatThrownBy(() -> unreleaseShipment.execute(
                        new UnreleaseShipmentCommand(shipment.id(), otherOwner, STAFF_ID, "不是我的", T0)))
                .isInstanceOf(BusinessAccessDeniedException.class);
        assertThatThrownBy(() -> expediteShipment.execute(
                        new ExpediteShipmentCommand(shipment.id(), otherOwner, STAFF_ID, "不是我的", T0)))
                .isInstanceOf(BusinessAccessDeniedException.class);

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.RELEASED);
        assertThat(shipment.expeditedAt()).isNull();
    }

    @Test
    void expeditesOnceAndRecordsWhoAndWhy() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        ExpediteShipmentCommand command = new ExpediteShipmentCommand(
                shipment.id(), AccessibleOwners.all(), STAFF_ID, "客戶加價急件", T0.plusSeconds(12));

        assertThat(expediteShipment.execute(command)).isTrue();
        assertThat(expediteShipment.execute(command)).isFalse();

        assertThat(shipment.expeditedAt()).isEqualTo(T0.plusSeconds(12));
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CREATED);
        assertThat(records.all())
                .filteredOn(saved -> saved.type() == ShipmentRecordType.EXPEDITED)
                .containsExactly(
                        ShipmentRecord.withReason(shipment.id(), ShipmentRecordType.EXPEDITED, STAFF_ID, "客戶加價急件"));
    }

    @Test
    void rejectsExpediteOncePickingHasStarted() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);
        var firstTask = pickingWork(shipment).pickTasks().getFirst();
        confirmPick.handle(pickCommand(firstTask, T0.plusSeconds(20)));

        assertThatThrownBy(() -> expediteShipment.execute(new ExpediteShipmentCommand(
                        shipment.id(), AccessibleOwners.all(), STAFF_ID, "太晚了", T0.plusSeconds(30))))
                .isInstanceOfSatisfying(
                        DomainConflictException.class,
                        exception ->
                                assertThat(exception.errorCode()).isEqualTo(ShipmentErrorCode.NOT_AWAITING_PICKING));
        assertThat(shipment.expeditedAt()).isNull();
    }

    @Test
    void cancelsAShipmentThatIsWaitingForStock() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        release(shipment);
        holdShipment.execute(new HoldShipmentForStockCommand(shipment.stockOperationId()));

        cancelShipment.handle(
                new CancelShipmentCommand(nextId(), shipment.id(), T0.plusSeconds(20), "customer request"));

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CANCELLED);
        assertThat(publications).hasSize(1);
    }

    @Test
    void ignoresLocationsAndShortagesThatArriveAfterCancellation() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        release(shipment);
        CreatePickingWorkCommand lateAnswer = pickingWorkCommand(shipment);
        cancelShipment.handle(
                new CancelShipmentCommand(nextId(), shipment.id(), T0.plusSeconds(20), "customer request"));

        createPickingWork.execute(lateAnswer);
        holdShipment.execute(new HoldShipmentForStockCommand(shipment.stockOperationId()));

        assertThat(pickingWorkStore.findByShipmentId(shipment.id())).isEmpty();
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CANCELLED);
    }

    @Test
    void returnsTheSameShipmentIdWhenThePickingCommandIsRetried() {
        CreateShipmentCommand firstCommand = createShipmentCommand(nextId(), nextId(), 70, T0.plusSeconds(3_600));

        CreateShipmentResult first = createShipment.handle(firstCommand);
        CreateShipmentCommand retry = new CreateShipmentCommand(
                nextId(),
                firstCommand.stockOperationId(),
                firstCommand.orderId(),
                firstCommand.ownerId(),
                firstCommand.facilityId(),
                firstCommand.lines(),
                firstCommand.dispatchBy(),
                firstCommand.releasePriority(),
                firstCommand.createdAt());
        CreateShipmentResult replayed = createShipment.handle(retry);

        assertThat(replayed.shipmentId()).isEqualTo(first.shipmentId());
        assertThat(shipmentRepository.findByStockOperationId(firstCommand.stockOperationId()))
                .hasValueSatisfying(shipment -> assertThat(shipment.id()).isEqualTo(first.shipmentId()));
    }

    @Test
    void cancelsAShipmentBeforeReleaseWithoutPretendingPhysicalPutbackIsNeeded() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));

        CancelShipmentStatus status = cancelShipment.handle(
                new CancelShipmentCommand(nextId(), shipment.id(), T0.plusSeconds(8), "customer request"));

        assertThat(status).isEqualTo(CancelShipmentStatus.ACCEPTED);
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CANCELLED);
        assertThat(shipment.cancellationStateValue()).contains(ShipmentCancellationState.COMPLETED);
        assertThat(pickingWorkStore.findByShipmentId(shipment.id())).isEmpty();
        assertThat(publications).singleElement().satisfies(publication -> {
            assertThat(publication.event()).isInstanceOf(ShipmentCancelledIntegrationEvent.class);
            assertThat(publication.occurredAt()).isEqualTo(T0.plusSeconds(90));
        });

        assertNothingToRelease(shipment);
        assertThat(released).isEmpty();
        assertThat(pickingWorkStore.findByShipmentId(shipment.id())).isEmpty();
    }

    @Test
    void acceptsTheSameCancellationRequestButRejectsAnotherImmutablePayload() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        CancelShipmentCommand first =
                new CancelShipmentCommand(nextId(), shipment.id(), T0.plusSeconds(8), "customer request");

        assertThat(cancelShipment.handle(first)).isEqualTo(CancelShipmentStatus.ACCEPTED);
        assertThat(cancelShipment.handle(first)).isEqualTo(CancelShipmentStatus.ALREADY_ACCEPTED);
        assertThat(publications).hasSize(1);

        assertThatThrownBy(() -> cancelShipment.handle(
                        new CancelShipmentCommand(nextId(), shipment.id(), T0.plusSeconds(8), "another request")))
                .isInstanceOfSatisfying(
                        DomainConflictException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(ShipmentErrorCode.CANCELLATION_REQUEST_CONFLICT))
                .hasMessageContaining("immutable cancellation request");
        assertThatThrownBy(() -> cancelShipment.handle(new CancelShipmentCommand(
                        first.requestId(), first.shipmentId(), first.requestedAt(), "another reason")))
                .isInstanceOfSatisfying(
                        DomainConflictException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(ShipmentErrorCode.CANCELLATION_REQUEST_CONFLICT))
                .hasMessageContaining("immutable cancellation request");
    }

    @Test
    void doesNotReleaseTheSameShipmentIntoAnotherWave() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        Wave first = release(shipment);

        assertNothingToRelease(shipment);

        assertThat(shipment.waveId()).isEqualTo(first.id());
        assertThat(waveRepository.waves).hasSize(1);
        assertThat(released).hasSize(1);
    }

    @Test
    void completesPickingAndTheRemainingShipmentDispatchFlow() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);

        confirmAllPickTasks(shipment);
        packShipment.handle(new PackShipmentCommand(shipment.id(), T0.plusSeconds(40)));
        stageShipment.handle(new StageShipmentCommand(shipment.id(), T0.plusSeconds(50)));
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.READY_FOR_DISPATCH);
        handOverShipment.handle(new HandOverShipmentCommand(shipment.id(), T0.plusSeconds(60)));

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.HANDED_OVER_TO_CARRIER);
        assertThat(pickingWork(shipment).pickTasks()).allMatch(task -> task.status() == PickTaskStatus.PICKED);
        assertThat(publications)
                .singleElement()
                .satisfies(publication ->
                        assertThat(publication.event()).isInstanceOf(ShipmentHandedOverIntegrationEvent.class));
        assertThat(records.typesOf(shipment.id()))
                .containsExactly(
                        ShipmentRecordType.CREATED,
                        ShipmentRecordType.RELEASED,
                        ShipmentRecordType.PICKING_STARTED,
                        ShipmentRecordType.PICKED,
                        ShipmentRecordType.PACKED,
                        ShipmentRecordType.STAGED,
                        ShipmentRecordType.HANDED_OVER);
    }

    @Test
    void allowsCompletedShipmentToPackBeforeTheOtherWaveWorkIsFinished() {
        Shipment first = createTwoLineShipment(80, T0.plusSeconds(3_600));
        Shipment second = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(first, second);

        confirmAllPickTasks(first);
        packShipment.handle(new PackShipmentCommand(first.id(), T0.plusSeconds(40)));

        assertThat(first.status()).isEqualTo(ShipmentStatus.PACKED);
        assertThat(second.status()).isEqualTo(ShipmentStatus.RELEASED);

        confirmAllPickTasks(second);
        assertThat(second.status()).isEqualTo(ShipmentStatus.PICKED);
    }

    @Test
    void givesEachPickerADifferentShipmentAndTheSameOneAgainUntilItIsPicked() {
        Shipment first = createTwoLineShipment(70, T0.plusSeconds(3_600));
        Shipment second = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(first, second);

        PickingWorkView annsWork = startPicking(ANN).orElseThrow();
        PickingWorkView bensWork = startPicking(BEN).orElseThrow();

        assertThat(annsWork.shipmentId()).isEqualTo(first.id());
        assertThat(annsWork.externalOrderNo()).isEqualTo(first.externalOrderNo());
        assertThat(annsWork.pickerId()).isEqualTo(ANN);
        assertThat(bensWork.shipmentId()).isEqualTo(second.id());
        assertThat(startPicking(ANN)).contains(annsWork);
        assertThat(currentPickingWork.find(new GetCurrentPickingWorkQuery(FACILITY_ID, ANN)))
                .contains(annsWork);
        assertThat(startPicking(CAT)).isEmpty();
        assertThat(currentPickingWork.find(new GetCurrentPickingWorkQuery(FACILITY_ID, CAT)))
                .isEmpty();
        assertThat(first.status()).isEqualTo(ShipmentStatus.PICKING);
        assertThat(records.all())
                .filteredOn(saved -> saved.type() == ShipmentRecordType.PICKING_STARTED)
                .extracting(ShipmentRecord::shipmentId, ShipmentRecord::userId)
                .containsExactly(tuple(first.id(), ANN), tuple(second.id(), BEN));
    }

    @Test
    void recordsWhoPickedEachTaskAndWhoFinishedTheShipment() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);
        PickingWorkView work = startPicking(ANN).orElseThrow();

        PickingWorkView afterFirst =
                confirmScannedPick.handle(scan(ANN, work.pickTasks().get(0)));
        assertThat(afterFirst.status()).isEqualTo("IN_PROGRESS");
        confirmScannedPick.handle(scan(ANN, work.pickTasks().get(0)));
        PickingWorkView done =
                confirmScannedPick.handle(scan(ANN, work.pickTasks().get(1)));

        assertThat(done.status()).isEqualTo("COMPLETED");
        assertThat(done.pickTasks()).allSatisfy(task -> {
            assertThat(task.status()).isEqualTo("PICKED");
            assertThat(task.pickedBy()).isEqualTo(ANN);
        });
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.PICKED);
        assertThat(records.all())
                .filteredOn(saved -> saved.type() == ShipmentRecordType.PICKED)
                .extracting(ShipmentRecord::userId)
                .containsExactly(ANN);
        assertThat(startPicking(ANN)).isEmpty();
    }

    @Test
    void rejectsAQuantityOtherThanTheRequestedOne() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);
        PickTaskView task = startPicking(ANN).orElseThrow().pickTasks().getFirst();

        assertThatThrownBy(() -> confirmScannedPick.handle(scan(ANN, task, task.requestedQuantity() - 1)))
                .isInstanceOfSatisfying(
                        ApplicationRuleViolationException.class,
                        exception ->
                                assertThat(exception.errorCode()).isEqualTo(PickingProcessErrorCode.QUANTITY_MISMATCH));
        assertThat(pickingWork(shipment).pickTasks()).allMatch(pending -> pending.status() == PickTaskStatus.PENDING);
    }

    @Test
    void stopsThePickerOnceCancellationIsRequested() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);
        PickingWorkView work = startPicking(ANN).orElseThrow();
        confirmScannedPick.handle(scan(ANN, work.pickTasks().get(0)));
        cancelShipment.handle(
                new CancelShipmentCommand(nextId(), shipment.id(), T0.plusSeconds(30), "customer request"));

        assertThatThrownBy(() ->
                        confirmScannedPick.handle(scan(ANN, work.pickTasks().get(1))))
                .isInstanceOfSatisfying(
                        ApplicationConflictException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(PickingProcessErrorCode.STOPPED_BY_CANCELLATION));

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CANCELLING);
        assertThat(currentPickingWork.find(new GetCurrentPickingWorkQuery(FACILITY_ID, ANN)))
                .hasValueSatisfying(
                        current -> assertThat(current.stoppedByCancellation()).isTrue());
        assertThat(confirmScannedPick.handle(scan(ANN, work.pickTasks().get(0))).stoppedByCancellation())
                .isTrue();
        assertThatThrownBy(() -> takeOverPickingWork.execute(
                        new TakeOverPickingWorkCommand(work.pickingWorkId(), AccessibleOwners.all(), BEN, "換班")))
                .isInstanceOf(ApplicationConflictException.class);
    }

    @Test
    void takesOverWithAReasonOnlyWhenThePickerHasNothingInHand() {
        Shipment first = createTwoLineShipment(70, T0.plusSeconds(3_600));
        Shipment second = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(first, second);
        PickingWorkView annsWork = startPicking(ANN).orElseThrow();
        startPicking(BEN);
        confirmScannedPick.handle(scan(ANN, annsWork.pickTasks().get(0)));

        assertThatThrownBy(() -> takeOverPickingWork.execute(
                        new TakeOverPickingWorkCommand(annsWork.pickingWorkId(), AccessibleOwners.all(), BEN, "換班")))
                .isInstanceOfSatisfying(
                        ApplicationConflictException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(PickingProcessErrorCode.PICKER_HAS_UNFINISHED_WORK));

        TakeOverPickingWorkCommand takeOver =
                new TakeOverPickingWorkCommand(annsWork.pickingWorkId(), AccessibleOwners.all(), CAT, " 安下班了 ");
        assertThat(takeOverPickingWork.execute(takeOver)).isTrue();
        assertThat(takeOverPickingWork.execute(takeOver)).isFalse();

        assertThat(records.all())
                .filteredOn(saved -> saved.type() == ShipmentRecordType.PICKING_TAKEN_OVER)
                .extracting(ShipmentRecord::shipmentId, ShipmentRecord::userId, ShipmentRecord::reason)
                .containsExactly(tuple(first.id(), CAT, "安下班了"));
        assertThatThrownBy(() ->
                        confirmScannedPick.handle(scan(ANN, annsWork.pickTasks().get(1))))
                .isInstanceOfSatisfying(
                        DomainConflictException.class,
                        exception ->
                                assertThat(exception.errorCode()).isEqualTo(PickingErrorCode.HELD_BY_ANOTHER_PICKER));
        PickingWorkView done =
                confirmScannedPick.handle(scan(CAT, annsWork.pickTasks().get(1)));
        assertThat(done.pickTasks()).extracting(PickTaskView::pickedBy).containsExactly(ANN, CAT);
        assertThat(startPicking(ANN)).isEmpty();
    }

    @Test
    void refusesToConfirmOrTakeOverAnotherOwnersPicking() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);
        PickingWorkView work = startPicking(ANN).orElseThrow();
        AccessibleOwners otherOwner = AccessibleOwners.only(Set.of(new UUID(0, 11)));
        PickTaskView task = work.pickTasks().getFirst();

        assertThatThrownBy(() -> confirmScannedPick.handle(new ConfirmScannedPickCommand(
                        task.pickTaskId(),
                        otherOwner,
                        ANN,
                        task.sourceLocationId(),
                        task.skuCode(),
                        task.requestedQuantity(),
                        false,
                        null,
                        null,
                        T0.plusSeconds(20))))
                .isInstanceOf(BusinessAccessDeniedException.class);
        assertThatThrownBy(() -> takeOverPickingWork.execute(
                        new TakeOverPickingWorkCommand(work.pickingWorkId(), otherOwner, BEN, "不是我的")))
                .isInstanceOf(BusinessAccessDeniedException.class);
        assertThat(startNextPickingWork.handle(
                        new StartNextPickingWorkCommand(FACILITY_ID, otherOwner, BEN, T0.plusSeconds(20))))
                .isEmpty();
    }

    @Test
    void cancelsReleasedWorkWithoutPhysicalPutback() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);

        CancelShipmentStatus status = cancelShipment.handle(
                new CancelShipmentCommand(nextId(), shipment.id(), T0.plusSeconds(20), "customer request"));

        assertThat(status).isEqualTo(CancelShipmentStatus.ACCEPTED);
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CANCELLED);
        assertThat(pickingWork(shipment).pickTasks()).allMatch(task -> task.status() == PickTaskStatus.CANCELLED);
    }

    @Test
    void asksForPutbackAfterPhysicalPickingStarted() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);
        var firstTask = pickingWork(shipment).pickTasks().getFirst();
        confirmPick.handle(pickCommand(firstTask, T0.plusSeconds(20)));

        CancelShipmentStatus status = cancelShipment.handle(
                new CancelShipmentCommand(nextId(), shipment.id(), T0.plusSeconds(30), "customer request"));

        assertThat(status).isEqualTo(CancelShipmentStatus.ACCEPTED);
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CANCELLING);
        assertThat(shipment.cancellationStateValue()).contains(ShipmentCancellationState.REQUESTED);
        assertThat(shipmentRepository.findById(shipment.id())).contains(shipment);
        assertThat(publications).isEmpty();

        Instant completedAt = T0.plusSeconds(40);
        completeShipmentCancellation.execute(new CompleteShipmentCancellationCommand(shipment.id(), completedAt));

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CANCELLED);
        assertThat(shipment.cancellationStateValue()).contains(ShipmentCancellationState.COMPLETED);
        assertThat(shipment.cancelledAt()).isEqualTo(completedAt);
        assertThat(firstTask.status()).isEqualTo(PickTaskStatus.PICKED);
        assertThat(firstTask.pickedQuantity()).isEqualTo(firstTask.requestedQuantity());
        assertThat(publications)
                .singleElement()
                .satisfies(publication ->
                        assertThat(publication.event()).isInstanceOf(ShipmentCancelledIntegrationEvent.class));
    }

    @Test
    void closesShipmentDispatchWhenAPackedShipmentCancellationCompletes() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);
        confirmAllPickTasks(shipment);
        packShipment.handle(new PackShipmentCommand(shipment.id(), T0.plusSeconds(40)));

        cancelShipment.handle(
                new CancelShipmentCommand(nextId(), shipment.id(), T0.plusSeconds(50), "customer request"));
        completeShipmentCancellation.execute(
                new CompleteShipmentCancellationCommand(shipment.id(), T0.plusSeconds(60)));

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CANCELLED);
        assertThat(shipmentDispatchStore
                        .findByShipmentId(shipment.id())
                        .map(shipmentDispatch -> shipmentDispatch.status()))
                .contains(ShipmentDispatchStatus.CANCELLED);
        assertThatThrownBy(() -> stageShipment.handle(new StageShipmentCommand(shipment.id(), T0.plusSeconds(70))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Only a packed ShipmentDispatch");
    }

    @Test
    void treatsRepeatedCommandsAsIdempotentRedeliveries() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        ReleaseWaveCommand release = releaseCommand(nextId(), shipment);
        ReleaseWaveResult firstRelease = releaseWave.handle(release);
        assertThat(releaseWave.handle(release)).isEqualTo(firstRelease);
        assertThat(released).hasSize(1);
        assertThat(waveRepository.waves).hasSize(1);
        createPickingWork.execute(pickingWorkCommand(shipment));
        UUID workId = pickingWork(shipment).id();
        createPickingWork.execute(pickingWorkCommand(shipment));
        assertThat(pickingWork(shipment).id()).isEqualTo(workId);

        for (int index = 0; index < pickingWork(shipment).pickTasks().size(); index++) {
            var task = pickingWork(shipment).pickTasks().get(index);
            ConfirmPickCommand pick = pickCommand(task, T0.plusSeconds(20 + index));
            confirmPick.handle(pick);
            confirmPick.handle(pick);
        }

        PackShipmentCommand pack = new PackShipmentCommand(shipment.id(), T0.plusSeconds(40));
        packShipment.handle(pack);
        packShipment.handle(pack);

        StageShipmentCommand stage = new StageShipmentCommand(shipment.id(), T0.plusSeconds(50));
        stageShipment.handle(stage);
        stageShipment.handle(stage);

        HandOverShipmentCommand handover = new HandOverShipmentCommand(shipment.id(), T0.plusSeconds(60));
        handOverShipment.handle(handover);
        int afterHandover = publications.size();
        handOverShipment.handle(handover);
        assertThat(publications).hasSize(afterHandover);
        assertThat(records.typesOf(shipment.id()))
                .as("每個動作重送一次，紀錄仍然各只有一筆")
                .containsExactly(
                        ShipmentRecordType.CREATED,
                        ShipmentRecordType.RELEASED,
                        ShipmentRecordType.PICKING_STARTED,
                        ShipmentRecordType.PICKED,
                        ShipmentRecordType.PACKED,
                        ShipmentRecordType.STAGED,
                        ShipmentRecordType.HANDED_OVER);
    }

    @Test
    void rejectsCancellationAfterCustodyHandover() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);
        confirmAllPickTasks(shipment);
        packShipment.handle(new PackShipmentCommand(shipment.id(), T0.plusSeconds(40)));
        stageShipment.handle(new StageShipmentCommand(shipment.id(), T0.plusSeconds(50)));
        handOverShipment.handle(new HandOverShipmentCommand(shipment.id(), T0.plusSeconds(60)));

        CancelShipmentCommand cancel =
                new CancelShipmentCommand(nextId(), shipment.id(), T0.plusSeconds(70), "customer request");
        CancelShipmentStatus status = cancelShipment.handle(cancel);

        assertThat(status).isEqualTo(CancelShipmentStatus.REJECTED);
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.HANDED_OVER_TO_CARRIER);
        assertThat(shipment.cancellationStateValue()).contains(ShipmentCancellationState.REJECTED);
        // 同一個申請重送仍然被拒絕，但只留一筆紀錄。
        assertThat(cancelShipment.handle(cancel)).isEqualTo(CancelShipmentStatus.REJECTED);
        assertThat(records.all())
                .filteredOn(saved -> saved.type() == ShipmentRecordType.CANCELLATION_REJECTED)
                .containsExactly(ShipmentRecord.forCancellation(
                        shipment.id(), ShipmentRecordType.CANCELLATION_REJECTED, cancel.requestId()));
    }

    private Wave release(Shipment... shipments) {
        UUID waveId = nextId();
        releaseWave.handle(releaseCommand(waveId, shipments));
        return waveRepository.findById(waveId).orElseThrow();
    }

    private Wave releaseWithLocations(Shipment... shipments) {
        Wave wave = release(shipments);
        Stream.of(shipments)
                .filter(shipment -> shipment.status() == ShipmentStatus.RELEASED)
                .forEach(shipment -> createPickingWork.execute(pickingWorkCommand(shipment)));
        return wave;
    }

    private ReleaseWaveCommand releaseCommand(UUID waveId, Shipment... shipments) {
        return new ReleaseWaveCommand(
                waveId,
                FACILITY_ID,
                null,
                null,
                Stream.of(shipments).map(Shipment::id).toList(),
                T0.plusSeconds(10),
                STAFF_ID);
    }

    private void assertNothingToRelease(Shipment shipment) {
        assertThatThrownBy(() -> releaseWave.handle(releaseCommand(nextId(), shipment)))
                .isInstanceOfSatisfying(
                        ApplicationConflictException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(WaveApplicationErrorCode.NO_RELEASABLE_SHIPMENT));
    }

    private UnreleaseShipmentCommand unreleaseCommand(Shipment shipment, String reason) {
        return new UnreleaseShipmentCommand(
                shipment.id(), AccessibleOwners.all(), STAFF_ID, reason, T0.plusSeconds(15));
    }

    /** 儲位結果帶著出貨單當下的波次，跟 Inventory 帶回的一樣。 */
    private CreatePickingWorkCommand pickingWorkCommand(Shipment shipment) {
        return new CreatePickingWorkCommand(
                shipment.stockOperationId(),
                shipment.waveId(),
                shipment.lines().stream()
                        .map(line -> pick(line, line.quantity()))
                        .toList());
    }

    private CreatePickingWorkCommand.Pick pick(ShipmentLine line, int quantity) {
        return new CreatePickingWorkCommand.Pick(line.orderLineId(), line.moveId(), line.skuCode(), nextId(), quantity);
    }

    private Optional<PickingWorkView> startPicking(UUID pickerId) {
        return startNextPickingWork.handle(
                new StartNextPickingWorkCommand(FACILITY_ID, AccessibleOwners.all(), pickerId, T0.plusSeconds(18)));
    }

    private ConfirmScannedPickCommand scan(UUID pickerId, PickTaskView task) {
        return scan(pickerId, task, task.requestedQuantity());
    }

    private ConfirmScannedPickCommand scan(UUID pickerId, PickTaskView task, int quantity) {
        return new ConfirmScannedPickCommand(
                task.pickTaskId(),
                AccessibleOwners.all(),
                pickerId,
                task.sourceLocationId(),
                task.skuCode(),
                quantity,
                false,
                null,
                null,
                T0.plusSeconds(20));
    }

    /** 系統確認一筆揀貨；工作還沒開始時先由系統開始。 */
    private ConfirmPickCommand pickCommand(PickTask task, Instant confirmedAt) {
        pickingWorkStore
                .findByPickTaskId(task.id())
                .filter(PickingWork::isUnstarted)
                .ifPresent(work -> startPickingWork.handle(new StartPickingWorkCommand(work.id(), null, confirmedAt)));
        return new ConfirmPickCommand(
                task.id(),
                null,
                task.sourceLocationId(),
                task.skuCode(),
                task.requestedQuantity(),
                true,
                task.expiryDate(),
                null,
                confirmedAt);
    }

    private void confirmAllPickTasks(Shipment shipment) {
        for (int index = 0; index < pickingWork(shipment).pickTasks().size(); index++) {
            var task = pickingWork(shipment).pickTasks().get(index);
            confirmPick.handle(pickCommand(task, T0.plusSeconds(20 + index)));
        }
    }

    private Shipment createTwoLineShipment(int releasePriority, Instant dispatchBy) {
        CreateShipmentCommand command = createShipmentCommand(nextId(), nextId(), releasePriority, dispatchBy);
        CreateShipmentResult result = createShipment.handle(command);
        return shipmentRepository.findById(result.shipmentId()).orElseThrow();
    }

    private PickingWork pickingWork(Shipment shipment) {
        return pickingWorkStore.findByShipmentId(shipment.id()).orElseThrow();
    }

    private CreateShipmentCommand createShipmentCommand(
            UUID shipmentId, UUID stockOperationId, int releasePriority, Instant dispatchBy) {
        return new CreateShipmentCommand(
                shipmentId,
                stockOperationId,
                nextId(),
                OWNER_ID,
                FACILITY_ID,
                List.of(
                        new MovementLine(nextId(), nextId(), "SKU-A", 3),
                        new MovementLine(nextId(), nextId(), "SKU-B", 2)),
                dispatchBy,
                releasePriority,
                T0);
    }

    private UUID nextId() {
        return new UUID(0, sequence.incrementAndGet());
    }

    private static BusinessClock fixedClock() {
        return new BusinessClock() {
            @Override
            public LocalDate today() {
                return LocalDate.of(2026, 8, 6);
            }

            @Override
            public Instant instant() {
                return T0.plusSeconds(90);
            }
        };
    }

    private static final class InMemoryShipmentStore implements ShipmentStore {

        private final Map<UUID, Shipment> shipments = new LinkedHashMap<>();

        @Override
        public Optional<Shipment> findById(UUID shipmentId) {
            return Optional.ofNullable(shipments.get(shipmentId));
        }

        @Override
        public Optional<Shipment> findByStockOperationId(UUID stockOperationId) {
            return shipments.values().stream()
                    .filter(shipment -> shipment.stockOperationId().equals(stockOperationId))
                    .findFirst();
        }

        @Override
        public Optional<Shipment> claimByStockOperationId(UUID stockOperationId) {
            return findByStockOperationId(stockOperationId);
        }

        @Override
        public List<Shipment> findByOrderId(UUID orderId) {
            return shipments.values().stream()
                    .filter(shipment -> shipment.orderId().equals(orderId))
                    .toList();
        }

        @Override
        public List<UUID> findCreatedAtOrBefore(Instant cutoff, int limit) {
            return shipments.values().stream()
                    .filter(shipment -> shipment.status() == ShipmentStatus.CREATED)
                    .filter(shipment -> !shipment.createdAt().isAfter(cutoff))
                    .sorted(Comparator.comparing(Shipment::createdAt).thenComparing(Shipment::id))
                    .map(Shipment::id)
                    .limit(limit)
                    .toList();
        }

        @Override
        public List<UUID> findCancelling(int limit) {
            return shipments.values().stream()
                    .filter(shipment -> shipment.status() == ShipmentStatus.CANCELLING)
                    .sorted(Comparator.comparing(Shipment::cancellationRequestedAt)
                            .thenComparing(Shipment::id))
                    .map(Shipment::id)
                    .limit(limit)
                    .toList();
        }

        @Override
        public void save(Shipment shipment) {
            shipments.put(shipment.id(), shipment);
        }
    }

    /** 依建立順序領取；真正的排序與同時領取由資料庫查詢負責，在 SIT 驗證。 */
    private final class InMemoryPickingQueueStore implements PickingQueueStore {

        @Override
        public void serializeClaimsOf(UUID pickerId) {}

        @Override
        public Optional<UUID> findUnfinishedWorkId(UUID pickerId, UUID facilityId) {
            return pickingWorkStore.all().stream()
                    .filter(work -> work.status() == PickingWorkStatus.IN_PROGRESS
                            || work.status() == PickingWorkStatus.EXCEPTION)
                    .filter(work -> work.isHeldBy(pickerId))
                    .map(PickingWork::id)
                    .findFirst();
        }

        @Override
        public Optional<UUID> lockNextUnstartedWorkId(UUID facilityId, AccessibleOwners owners) {
            return pickingWorkStore.all().stream()
                    .filter(PickingWork::isUnstarted)
                    .filter(work -> shipmentRepository
                            .findById(work.shipmentId())
                            .filter(shipment -> shipment.facilityId().equals(facilityId)
                                    && shipment.status() == ShipmentStatus.RELEASED
                                    && owners.includes(shipment.ownerId()))
                            .isPresent())
                    .map(PickingWork::id)
                    .findFirst();
        }
    }

    private static final class InMemoryWaveStore implements WaveStore {

        private final Map<UUID, Wave> waves = new LinkedHashMap<>();

        @Override
        public Optional<Wave> findById(UUID waveId) {
            return Optional.ofNullable(waves.get(waveId));
        }

        @Override
        public void save(Wave wave) {
            waves.put(wave.id(), wave);
        }
    }
}
