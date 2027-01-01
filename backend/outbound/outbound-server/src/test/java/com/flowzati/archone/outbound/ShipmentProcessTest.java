package com.flowzati.archone.outbound;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.flowzati.archone.contracts.outbound.v1.PutbackConfirmedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentCancelledIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentHandedOverIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.UnreturnedGoodsReportedIntegrationEvent;
import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.ApplicationRuleViolationException;
import com.flowzati.archone.foundation.error.BusinessAccessDeniedException;
import com.flowzati.archone.foundation.error.DomainConflictException;
import com.flowzati.archone.foundation.error.DomainRuleViolationException;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.messaging.events.IntegrationEventPublication;
import com.flowzati.archone.outbound.packing.application.enums.PackingApplicationErrorCode;
import com.flowzati.archone.outbound.packing.domain.enums.CartonRecordType;
import com.flowzati.archone.outbound.packing.domain.enums.PackingErrorCode;
import com.flowzati.archone.outbound.packing.domain.valueobject.CarrierRequirements;
import com.flowzati.archone.outbound.packing.domain.valueobject.CartonLine;
import com.flowzati.archone.outbound.packing.domain.valueobject.CartonRecord;
import com.flowzati.archone.outbound.packing.domain.valueobject.PackingProblem;
import com.flowzati.archone.outbound.picking.application.event.PickShortageReported;
import com.flowzati.archone.outbound.picking.application.invocation.ConfirmPickCommand;
import com.flowzati.archone.outbound.picking.application.invocation.StartPickingWorkCommand;
import com.flowzati.archone.outbound.picking.application.result.PickTaskView;
import com.flowzati.archone.outbound.picking.application.usecase.ConfirmPickUsecase;
import com.flowzati.archone.outbound.picking.application.usecase.StartPickingWorkUsecase;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.picking.domain.entity.PickTask;
import com.flowzati.archone.outbound.picking.domain.enums.PickShortageReason;
import com.flowzati.archone.outbound.picking.domain.enums.PickTaskStatus;
import com.flowzati.archone.outbound.picking.domain.enums.PickingErrorCode;
import com.flowzati.archone.outbound.picking.domain.enums.PickingWorkStatus;
import com.flowzati.archone.outbound.process.application.enums.PackingProcessErrorCode;
import com.flowzati.archone.outbound.process.application.enums.PickingProcessErrorCode;
import com.flowzati.archone.outbound.process.application.enums.PutbackProcessErrorCode;
import com.flowzati.archone.outbound.process.application.invocation.ChangeCartonShippingDetailsCommand;
import com.flowzati.archone.outbound.process.application.invocation.CompletePackingCommand;
import com.flowzati.archone.outbound.process.application.invocation.ConfirmGoodsFoundCommand;
import com.flowzati.archone.outbound.process.application.invocation.ConfirmScannedPickCommand;
import com.flowzati.archone.outbound.process.application.invocation.CreatePickingWorkCommand;
import com.flowzati.archone.outbound.process.application.invocation.GetCurrentPickingWorkQuery;
import com.flowzati.archone.outbound.process.application.invocation.PackCartonsCommand;
import com.flowzati.archone.outbound.process.application.invocation.PutBackGoodsCommand;
import com.flowzati.archone.outbound.process.application.invocation.RemoveCartonsCommand;
import com.flowzati.archone.outbound.process.application.invocation.ReportUnreturnedGoodsCommand;
import com.flowzati.archone.outbound.process.application.invocation.StartNextPickingWorkCommand;
import com.flowzati.archone.outbound.process.application.invocation.StartPackingCommand;
import com.flowzati.archone.outbound.process.application.invocation.TakeOverPickingWorkCommand;
import com.flowzati.archone.outbound.process.application.invocation.UnreleaseShipmentCommand;
import com.flowzati.archone.outbound.process.application.result.PackingView;
import com.flowzati.archone.outbound.process.application.result.PickingWorkView;
import com.flowzati.archone.outbound.process.application.service.PackingService;
import com.flowzati.archone.outbound.process.application.service.PickingWorkViewService;
import com.flowzati.archone.outbound.process.application.service.PutbackService;
import com.flowzati.archone.outbound.process.application.store.PickingQueueStore;
import com.flowzati.archone.outbound.process.application.usecase.ChangeCartonShippingDetailsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.CompletePackingUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ConfirmGoodsFoundUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ConfirmScannedPickUsecase;
import com.flowzati.archone.outbound.process.application.usecase.CreatePickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.GetCurrentPickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.PackCartonsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.PutBackGoodsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.RemoveCartonsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ReportUnreturnedGoodsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.StartNextPickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.StartPackingUsecase;
import com.flowzati.archone.outbound.process.application.usecase.TakeOverPickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.UnreleaseShipmentUsecase;
import com.flowzati.archone.outbound.putback.domain.aggregate.PutbackWork;
import com.flowzati.archone.outbound.putback.domain.entity.PutbackLine;
import com.flowzati.archone.outbound.putback.domain.enums.PutbackErrorCode;
import com.flowzati.archone.outbound.putback.domain.enums.PutbackRecordType;
import com.flowzati.archone.outbound.putback.domain.valueobject.FoundGoods;
import com.flowzati.archone.outbound.putback.domain.valueobject.PutbackRecord;
import com.flowzati.archone.outbound.putback.infrastructure.messaging.PutbackConfirmedIntegrationEventAdapter;
import com.flowzati.archone.outbound.putback.infrastructure.messaging.UnreturnedGoodsReportedIntegrationEventAdapter;
import com.flowzati.archone.outbound.settings.application.invocation.UpdateOutboundSettingsCommand;
import com.flowzati.archone.outbound.settings.application.usecase.UpdateOutboundSettingsUsecase;
import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettings;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentReleased;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentUnreleased;
import com.flowzati.archone.outbound.shipment.application.invocation.CancelShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.CreateShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.ExpediteShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.HandOverShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.HoldShipmentForStockCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.MovementLine;
import com.flowzati.archone.outbound.shipment.application.invocation.StageShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.result.CreateShipmentResult;
import com.flowzati.archone.outbound.shipment.application.result.ShipmentOrderSource;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.application.usecase.CancelShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.CompleteShipmentCancellationUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.CreateShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.ExpediteShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.HandOverShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.HoldShipmentForStockUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.StageShipmentUsecase;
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
import com.flowzati.archone.outbound.shipment.infrastructure.messaging.ShipmentHandedOverIntegrationEventAdapter;
import com.flowzati.archone.outbound.testsupport.InMemoryOutboundSettingsStore;
import com.flowzati.archone.outbound.testsupport.InMemoryPackingStores;
import com.flowzati.archone.outbound.testsupport.InMemoryPickingWorkStore;
import com.flowzati.archone.outbound.testsupport.InMemoryPutbackStores;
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
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
    private final InMemoryOutboundSettingsStore outboundSettingsStore = new InMemoryOutboundSettingsStore();
    private final InMemoryPackingStores packingStores = new InMemoryPackingStores();
    private final InMemoryPutbackStores putbackStores = new InMemoryPutbackStores();
    /** 倉庫裡可以放貨的儲位；不在裡面的掃了會被拒絕。 */
    private final Set<UUID> storageLocations = new HashSet<>();

    private final Map<UUID, CarrierRequirements> carrierRequirements = new HashMap<>();
    /** 下一張建立的出貨單交給哪一家物流商；{@code null} 表示用自己的車。 */
    private UUID nextCarrierId;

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
    private final List<PickShortageReported> pickShortages = new ArrayList<>();
    private ConfirmScannedPickUsecase confirmScannedPick;
    private TakeOverPickingWorkUsecase takeOverPickingWork;
    private PackingService packingService;
    private StartPackingUsecase startPacking;
    private PackCartonsUsecase packCartons;
    private ChangeCartonShippingDetailsUsecase changeCartonShippingDetails;
    private RemoveCartonsUsecase removeCartons;
    private CompletePackingUsecase completePacking;
    private StageShipmentUsecase stageShipment;
    private HandOverShipmentUsecase handOverShipment;
    private CancelShipmentUsecase cancelShipment;
    private ConfirmGoodsFoundUsecase confirmGoodsFound;
    private PutBackGoodsUsecase putBackGoods;
    private ReportUnreturnedGoodsUsecase reportUnreturnedGoods;

    @BeforeEach
    void setUp() {
        createShipment = new CreateShipmentUsecase(
                shipmentRepository,
                records,
                orderId -> Optional.of(new ShipmentOrderSource(
                        "SO-" + orderId,
                        nextCarrierId == null ? DeliveryMethod.OWN_FLEET : DeliveryMethod.CARRIER,
                        nextCarrierId,
                        "100",
                        "台北市測試路 1 號",
                        Map.of())));
        holdShipment = new HoldShipmentForStockUsecase(shipmentRepository);
        createPickingWork = new CreatePickingWorkUsecase(shipmentRepository, pickingWorkStore);
        var shipmentHandedOverPublisher = new ShipmentHandedOverIntegrationEventAdapter(publications::add);
        var shipmentCancelledPublisher = new ShipmentCancelledIntegrationEventAdapter(publications::add);
        var domainEvents = new SynchronousOutboundDomainEvents(
                shipmentRepository,
                outboundSettingsStore,
                records,
                pickingWorkStore,
                packingStores,
                putbackStores,
                shipmentCancelledPublisher,
                released::add);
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
        confirmScannedPick = new ConfirmScannedPickUsecase(
                pickingWorkStore, shipmentRepository, confirmPick, pickingWorkViews, records, pickShortages::add);
        takeOverPickingWork =
                new TakeOverPickingWorkUsecase(pickingWorkStore, shipmentRepository, pickingQueue, records);
        packingService = new PackingService(
                shipmentRepository,
                pickingWorkStore,
                packingStores.works(),
                packingStores.cartons(),
                carrierId -> Optional.ofNullable(carrierRequirements.get(carrierId)));
        startPacking = new StartPackingUsecase(packingService, packingStores.works(), shipmentRepository, records);
        packCartons = new PackCartonsUsecase(packingService, packingStores.cartons(), packingStores.records());
        changeCartonShippingDetails = new ChangeCartonShippingDetailsUsecase(
                packingService, packingStores.cartons(), packingStores.records());
        removeCartons = new RemoveCartonsUsecase(packingService, packingStores.cartons(), packingStores.records());
        stageShipment = new StageShipmentUsecase(shipmentRepository, records);
        completePacking = new CompletePackingUsecase(
                packingService, packingStores.works(), packingStores.cartons(), shipmentRepository, records);
        handOverShipment = new HandOverShipmentUsecase(shipmentRepository, records, shipmentHandedOverPublisher);
        cancelShipment = new CancelShipmentUsecase(
                shipmentRepository, records, shipmentCancelledPublisher, domainEvents, domainEvents, fixedClock());
        var putbackService =
                new PutbackService(putbackStores.works(), putbackStores.recordStore(), shipmentRepository, records);
        confirmGoodsFound = new ConfirmGoodsFoundUsecase(
                putbackService,
                putbackStores.works(),
                putbackStores.recordStore(),
                pickingWorkStore,
                records,
                new CompleteShipmentCancellationUsecase(
                        shipmentRepository, records, shipmentCancelledPublisher, domainEvents),
                new UnreturnedGoodsReportedIntegrationEventAdapter(publications::add),
                putbackStores.views());
        putBackGoods = new PutBackGoodsUsecase(
                putbackService,
                (facilityId, locationId) -> FACILITY_ID.equals(facilityId) && storageLocations.contains(locationId),
                new PutbackConfirmedIntegrationEventAdapter(publications::add),
                putbackStores.views());
        reportUnreturnedGoods = new ReportUnreturnedGoodsUsecase(
                putbackService,
                new UnreturnedGoodsReportedIntegrationEventAdapter(publications::add),
                putbackStores.views());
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
    @DisplayName("關閉集貨的倉庫，包裝完成就直接算已集貨，並由系統留下紀錄")
    void stagesTheShipmentWhenPackingIsCompletedInAFacilityWithoutStaging() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        requireStaging(shipment, false);
        releaseWithLocations(shipment);

        confirmAllPickTasks(shipment);
        packInOneCarton(shipment, T0.plusSeconds(40));

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.STAGED);
        assertThat(records.typesOf(shipment.id())).endsWith(ShipmentRecordType.PACKED, ShipmentRecordType.STAGED);
        handOverShipment.handle(new HandOverShipmentCommand(shipment.id(), T0.plusSeconds(60), null));
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.HANDED_OVER_TO_CARRIER);
    }

    @Test
    @DisplayName("集貨設定在放行時記下：之後修改只影響新放行的單，收回後重新放行用新的設定")
    void keepsTheStagingSettingFromTheTimeOfRelease() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        assertThat(shipment.stagingRequired()).isNull();
        releaseWave.handle(releaseCommand(nextId(), shipment));
        assertThat(shipment.stagingRequired()).isTrue();

        requireStaging(shipment, false);
        assertThat(shipment.stagingRequired()).isTrue();

        shipment.unrelease();
        assertThat(shipment.stagingRequired()).isNull();
        releaseWave.handle(releaseCommand(nextId(), shipment));
        assertThat(shipment.stagingRequired()).isFalse();
    }

    private void requireStaging(Shipment shipment, boolean stagingRequired) {
        new UpdateOutboundSettingsUsecase(outboundSettingsStore, fixedClock())
                .update(new UpdateOutboundSettingsCommand(
                        shipment.facilityId(), null, new OutboundSettings(stagingRequired), "測試"));
    }

    @Test
    void completesPickingThroughHandover() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);

        confirmAllPickTasks(shipment);
        packInOneCarton(shipment, T0.plusSeconds(40));
        stageShipment.handle(new StageShipmentCommand(shipment.id(), T0.plusSeconds(50), null));
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.STAGED);
        handOverShipment.handle(new HandOverShipmentCommand(shipment.id(), T0.plusSeconds(60), null));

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
                        ShipmentRecordType.PACKING_STARTED,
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
        packInOneCarton(first, T0.plusSeconds(40));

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
    void rejectsMoreThanTheRequestedQuantity() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);
        PickTaskView task = startPicking(ANN).orElseThrow().pickTasks().getFirst();

        assertThatThrownBy(() -> confirmScannedPick.handle(scan(ANN, task, task.requestedQuantity() + 1)))
                .isInstanceOfSatisfying(
                        ApplicationRuleViolationException.class,
                        exception ->
                                assertThat(exception.errorCode()).isEqualTo(PickingProcessErrorCode.QUANTITY_MISMATCH));
        assertThat(pickingWork(shipment).pickTasks()).allMatch(pending -> pending.status() == PickTaskStatus.PENDING);
    }

    @Test
    void reportsAShortageOnceAndRecordsWhoFoundIt() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);
        PickTaskView task = startPicking(ANN).orElseThrow().pickTasks().getFirst();
        ConfirmScannedPickCommand nothingThere = new ConfirmScannedPickCommand(
                task.pickTaskId(),
                AccessibleOwners.all(),
                ANN,
                task.sourceLocationId(),
                null,
                0,
                false,
                null,
                null,
                PickShortageReason.NOT_FOUND,
                T0.plusSeconds(20));

        confirmScannedPick.handle(nothingThere);
        PickingWorkView resent = confirmScannedPick.handle(nothingThere);

        assertThat(resent.pickTasks().getFirst())
                .extracting(PickTaskView::status, PickTaskView::shortageReason, PickTaskView::shortageStatus)
                .containsExactly("SHORT_PICKED", "NOT_FOUND", "FINDING");
        assertThat(pickShortages).singleElement().satisfies(reported -> {
            assertThat(reported.pickTaskId()).isEqualTo(task.pickTaskId());
            assertThat(reported.orderId()).isEqualTo(shipment.orderId());
            assertThat(reported.sourceLocationId()).isEqualTo(task.sourceLocationId());
            assertThat(reported.shortQuantity()).isEqualTo(task.requestedQuantity());
            assertThat(reported.reportedBy()).isEqualTo(ANN);
        });
        assertThat(records.all())
                .filteredOn(saved -> saved.type() == ShipmentRecordType.PICK_NOT_FOUND)
                .extracting(ShipmentRecord::userId)
                .containsExactly(ANN);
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
        Shipment next = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(next);
        assertThat(startPicking(ANN))
                .hasValueSatisfying(
                        started -> assertThat(started.stoppedByCancellation()).isFalse());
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
    void cancelsAtOnceWhenThePickerHasNotTakenAnythingYet() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);
        startPicking(ANN);

        cancel(shipment, 30);

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CANCELLED);
        assertThat(putbackStores.workOf(shipment.id())).isEmpty();
        assertThat(cancelledEvent().getPickedGoods()).isEmpty();
        assertThat(currentPickingWork.find(new GetCurrentPickingWorkQuery(FACILITY_ID, ANN)))
                .isEmpty();
    }

    @Test
    void holdsPickedGoodsUntilSomeoneFindsThemAndPutsThemBack() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);
        var firstTask = pickingWork(shipment).pickTasks().getFirst();
        confirmPick.handle(pickCommand(firstTask, T0.plusSeconds(20)));
        storageLocations.add(firstTask.sourceLocationId());

        cancel(shipment, 30);

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CANCELLING);
        assertThat(publications).isEmpty();
        PutbackWork work = putbackStores.workOf(shipment.id()).orElseThrow();
        assertThat(work.lines()).singleElement().satisfies(line -> {
            assertThat(line.pickTaskId()).isEqualTo(firstTask.id());
            assertThat(line.pickedQuantity()).isEqualTo(3);
        });
        PutBackGoodsCommand putback = putBackCommand(work, firstTask.sourceLocationId(), 3);
        assertThatThrownBy(() -> putBackGoods.handle(putback))
                .isInstanceOfSatisfying(
                        DomainConflictException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(PutbackErrorCode.GOODS_NOT_FOUND_YET));

        ConfirmGoodsFoundCommand found = foundCommand(work, 3, null);
        confirmGoodsFound.handle(found);
        confirmGoodsFound.handle(found);

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CANCELLED);
        assertThat(shipment.cancellationStateValue()).contains(ShipmentCancellationState.COMPLETED);
        assertThat(cancelledEvent().getPickedGoods())
                .containsExactly(new ShipmentCancelledIntegrationEvent.PickedGoods(
                        firstTask.id(), firstTask.moveId(), firstTask.sourceLocationId(), null, 3));

        putBackGoods.handle(putback);
        putBackGoods.handle(putback);

        assertThat(work.isCompleted()).isTrue();
        assertThat(publications).hasSize(2);
        assertThat(publications.getLast().event())
                .isInstanceOfSatisfying(PutbackConfirmedIntegrationEvent.class, event -> {
                    assertThat(event.getPutbackId()).isEqualTo(putback.putbackId());
                    assertThat(event.getQuantity()).isEqualTo(3);
                    assertThat(event.getPutBackBy()).isEqualTo(STAFF_ID);
                });
        assertThat(records.typesOf(shipment.id()))
                .endsWith(
                        ShipmentRecordType.CANCELLATION_STARTED,
                        ShipmentRecordType.GOODS_FOUND,
                        ShipmentRecordType.CANCELLED,
                        ShipmentRecordType.GOODS_PUT_BACK);
    }

    @Test
    void acceptsFewerGoodsOrGoodsThatCannotGoBackOnlyWithAReason() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);
        var firstTask = pickingWork(shipment).pickTasks().getFirst();
        confirmPick.handle(pickCommand(firstTask, T0.plusSeconds(20)));
        UUID otherLocation = nextId();
        storageLocations.add(otherLocation);
        cancel(shipment, 30);
        PutbackWork work = putbackStores.workOf(shipment.id()).orElseThrow();

        assertThatThrownBy(() -> confirmGoodsFound.handle(foundCommand(work, 2, " ")))
                .isInstanceOfSatisfying(
                        DomainRuleViolationException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(PutbackErrorCode.REASON_REQUIRED));
        confirmGoodsFound.handle(foundCommand(work, 2, "少一件"));

        assertThatThrownBy(() -> putBackGoods.handle(putBackCommand(work, nextId(), 1)))
                .isInstanceOfSatisfying(
                        ApplicationRuleViolationException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(PutbackProcessErrorCode.LOCATION_NOT_IN_FACILITY));
        putBackGoods.handle(putBackCommand(work, otherLocation, 1));
        assertThat(work.isCompleted()).isFalse();
        assertThatThrownBy(() -> putBackGoods.handle(putBackCommand(work, otherLocation, 2)))
                .isInstanceOfSatisfying(
                        DomainRuleViolationException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(PutbackErrorCode.QUANTITY_EXCEEDED));

        reportUnreturnedGoods.handle(new ReportUnreturnedGoodsCommand(
                work.id(), AccessibleOwners.all(), STAFF_ID, nextId(), firstTask.id(), 1, "外盒破了", T0.plusSeconds(80)));

        assertThat(work.isCompleted()).isTrue();
        assertThat(putbackStores.records())
                .extracting(PutbackRecord::type, PutbackRecord::quantity, PutbackRecord::reason)
                .containsExactly(
                        tuple(PutbackRecordType.FOUND, 2, "少一件"),
                        tuple(PutbackRecordType.PUT_BACK, 1, null),
                        tuple(PutbackRecordType.UNRETURNED, 1, "外盒破了"));
        // 先通知取消，庫存才知道沒找到的是哪一格；放不回去的也各通知一次。
        assertThat(publications)
                .extracting(publication -> publication.event().eventType())
                .containsExactly(
                        ShipmentCancelledIntegrationEvent.EVENT_TYPE,
                        UnreturnedGoodsReportedIntegrationEvent.EVENT_TYPE,
                        PutbackConfirmedIntegrationEvent.EVENT_TYPE,
                        UnreturnedGoodsReportedIntegrationEvent.EVENT_TYPE);
        assertThat(publications)
                .extracting(publication -> publication.event())
                .filteredOn(UnreturnedGoodsReportedIntegrationEvent.class::isInstance)
                .extracting(UnreturnedGoodsReportedIntegrationEvent.class::cast)
                .extracting(
                        UnreturnedGoodsReportedIntegrationEvent::getPickTaskId,
                        UnreturnedGoodsReportedIntegrationEvent::getQuantity,
                        UnreturnedGoodsReportedIntegrationEvent::getReason,
                        UnreturnedGoodsReportedIntegrationEvent::getReportedBy)
                .containsExactly(tuple(firstTask.id(), 1, "少一件", STAFF_ID), tuple(firstTask.id(), 1, "外盒破了", STAFF_ID));
    }

    @Test
    void refusesToHandleAnotherOwnersPutback() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);
        confirmPick.handle(pickCommand(pickingWork(shipment).pickTasks().getFirst(), T0.plusSeconds(20)));
        cancel(shipment, 30);
        PutbackWork work = putbackStores.workOf(shipment.id()).orElseThrow();

        assertThatThrownBy(() -> confirmGoodsFound.handle(new ConfirmGoodsFoundCommand(
                        work.id(),
                        AccessibleOwners.only(Set.of(new UUID(0, 11))),
                        STAFF_ID,
                        foundCommand(work, 3, null).foundGoods(),
                        T0.plusSeconds(60))))
                .isInstanceOf(BusinessAccessDeniedException.class);
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CANCELLING);
    }

    @Test
    void rejectsStagingAfterAPackedShipmentIsCancelled() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);
        confirmAllPickTasks(shipment);
        packInOneCarton(shipment, T0.plusSeconds(40));

        cancelShipment.handle(
                new CancelShipmentCommand(nextId(), shipment.id(), T0.plusSeconds(50), "customer request"));
        findAllGoods(shipment);

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CANCELLED);
        assertThatThrownBy(
                        () -> stageShipment.handle(new StageShipmentCommand(shipment.id(), T0.plusSeconds(70), null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Only a packed shipment can be staged");
    }

    @Test
    void packsEightyCartonsAtOnceEachWithItsOwnNumber() {
        Shipment shipment = pickedShipment(new MovementLine(nextId(), nextId(), "SKU-A", 960));

        PackingView started = startPacking.handle(startPackingCommand(shipment));
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.PACKING);
        assertThat(started.status()).isEqualTo("IN_PROGRESS");
        assertThat(started.lines()).containsExactly(new PackingView.Line("SKU-A", 960, 0));

        PackingView packed = packCartons.handle(packCommand(shipment, nextId(), 80, null, null, line("SKU-A", 12)));

        assertThat(packed.cartons()).hasSize(80);
        assertThat(packed.cartons())
                .extracting(PackingView.CartonView::cartonNo)
                .doesNotHaveDuplicates();
        assertThat(packed.cartons()).first().satisfies(carton -> {
            assertThat(carton.sequenceNo()).isEqualTo(1);
            assertThat(carton.cartonCount()).isEqualTo(80);
            assertThat(carton.lines()).containsExactly(new CartonLine("SKU-A", 12));
            assertThat(carton.packedBy()).isEqualTo(STAFF_ID);
        });
        assertThat(packed.cartons().getLast().sequenceNo()).isEqualTo(80);
        assertThat(packed.lines()).containsExactly(new PackingView.Line("SKU-A", 960, 960));
        assertThat(packed.problems()).isEmpty();
        assertThat(packingStores.recordsOf(packed.cartons().getFirst().cartonId()))
                .extracting(CartonRecord::type, CartonRecord::userId)
                .containsExactly(tuple(CartonRecordType.PACKED, STAFF_ID));

        PackingView completed = completePacking.handle(completeCommand(shipment));

        assertThat(completed.status()).isEqualTo("COMPLETED");
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.PACKED);
        assertThat(records.all())
                .filteredOn(record -> record.type() == ShipmentRecordType.PACKING_STARTED
                        || record.type() == ShipmentRecordType.PACKED)
                .extracting(ShipmentRecord::type, ShipmentRecord::userId)
                .containsExactly(
                        tuple(ShipmentRecordType.PACKING_STARTED, STAFF_ID),
                        tuple(ShipmentRecordType.PACKED, STAFF_ID));
    }

    @Test
    void cannotCompletePackingWhilePackedQuantitiesDifferFromPicked() {
        Shipment shipment = pickedTwoLineShipment();
        startPacking.handle(startPackingCommand(shipment));

        PackingView partlyPacked = packCartons.handle(packCommand(shipment, nextId(), 1, null, null, line("SKU-A", 2)));

        // 每個商品各自檢查，一次全部列出。
        assertThat(partlyPacked.problems())
                .containsExactly(
                        PackingProblem.quantityMismatch("SKU-A", 3, 2), PackingProblem.quantityMismatch("SKU-B", 2, 0));
        assertThatThrownBy(() -> completePacking.handle(completeCommand(shipment)))
                .isInstanceOfSatisfying(
                        DomainRuleViolationException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(PackingErrorCode.HAS_PROBLEMS));
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.PACKING);

        packCartons.handle(packCommand(shipment, nextId(), 1, null, null, line("SKU-A", 1), line("SKU-B", 2)));
        assertThat(completePacking.handle(completeCommand(shipment)).status()).isEqualTo("COMPLETED");
    }

    @Test
    void rejectsPackingMoreThanWasPickedOrASkuThatWasNotPicked() {
        Shipment shipment = pickedTwoLineShipment();
        startPacking.handle(startPackingCommand(shipment));
        packCartons.handle(packCommand(shipment, nextId(), 1, null, null, line("SKU-A", 2)));

        assertThatThrownBy(() -> packCartons.handle(packCommand(shipment, nextId(), 2, null, null, line("SKU-A", 1))))
                .isInstanceOfSatisfying(
                        DomainRuleViolationException.class,
                        exception ->
                                assertThat(exception.errorCode()).isEqualTo(PackingErrorCode.QUANTITY_EXCEEDS_PICKED));
        assertThatThrownBy(() -> packCartons.handle(packCommand(shipment, nextId(), 1, null, null, line("SKU-Z", 1))))
                .isInstanceOfSatisfying(
                        DomainRuleViolationException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(PackingErrorCode.SKU_NOT_PICKED));
        assertThat(packingStores.cartonsOf(shipment.id())).hasSize(1);
    }

    @Test
    void requiresAWeightOnEveryCartonOnlyWhenTheCarrierAsksForIt() {
        UUID weighing = carrier(new CarrierRequirements(true, true));
        Shipment shipment = pickedTwoLineShipment(weighing);
        startPacking.handle(startPackingCommand(shipment));
        PackingView packed =
                packCartons.handle(packCommand(shipment, nextId(), 1, null, null, line("SKU-A", 3), line("SKU-B", 2)));
        PackingView.CartonView carton = packed.cartons().getFirst();

        assertThat(packed.weightRequired()).isTrue();
        assertThat(packed.problems()).containsExactly(PackingProblem.weightMissing(carton.cartonNo()));
        assertThatThrownBy(() -> completePacking.handle(completeCommand(shipment)))
                .isInstanceOf(DomainRuleViolationException.class);

        PackingView weighed = changeCartonShippingDetails.handle(new ChangeCartonShippingDetailsCommand(
                shipment.id(), carton.cartonId(), owners(), ANN, "TRACK-1", 2_500));

        assertThat(weighed.problems()).isEmpty();
        assertThat(packingStores.recordsOf(carton.cartonId())).last().satisfies(record -> {
            assertThat(record.type()).isEqualTo(CartonRecordType.SHIPPING_DETAILS_CHANGED);
            assertThat(record.trackingNoBefore()).isNull();
            assertThat(record.weightGramsBefore()).isNull();
            assertThat(record.trackingNo()).isEqualTo("TRACK-1");
            assertThat(record.weightGrams()).isEqualTo(2_500);
            assertThat(record.userId()).isEqualTo(ANN);
        });
        // 送一樣的值不算修改，不會多一筆紀錄。
        changeCartonShippingDetails.handle(new ChangeCartonShippingDetailsCommand(
                shipment.id(), carton.cartonId(), owners(), ANN, " TRACK-1 ", 2_500));
        assertThat(packingStores.recordsOf(carton.cartonId())).hasSize(2);
        assertThat(completePacking.handle(completeCommand(shipment)).status()).isEqualTo("COMPLETED");

        // 沒有要求重量的物流商、自己的車：不填也能完成。
        Shipment ownFleet = pickedTwoLineShipment();
        packInOneCarton(ownFleet, T0.plusSeconds(40));
        assertThat(ownFleet.status()).isEqualTo(ShipmentStatus.PACKED);
    }

    @Test
    void sharesATrackingNumberWithinOneShipmentOnlyWhenTheCarrierAllowsItAndNeverAcrossShipments() {
        UUID sharing = carrier(new CarrierRequirements(false, true));
        UUID perCarton = carrier(new CarrierRequirements(false, false));

        Shipment shared = pickedTwoLineShipment(sharing);
        startPacking.handle(startPackingCommand(shared));
        packCartons.handle(packCommand(shared, nextId(), 1, "SHARED-1", null, line("SKU-A", 3)));
        PackingView sharedPacking =
                packCartons.handle(packCommand(shared, nextId(), 1, "SHARED-1", null, line("SKU-B", 2)));
        assertThat(sharedPacking.problems()).isEmpty();

        // 另一張單，同一家物流商：不能用同一個單號。
        Shipment other = pickedTwoLineShipment(sharing);
        startPacking.handle(startPackingCommand(other));
        assertThatThrownBy(
                        () -> packCartons.handle(packCommand(other, nextId(), 1, "SHARED-1", null, line("SKU-A", 3))))
                .isInstanceOfSatisfying(
                        ApplicationConflictException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(PackingApplicationErrorCode.TRACKING_NO_USED_BY_ANOTHER_SHIPMENT));
        // 另一家物流商的單號是另一套，不衝突。
        Shipment otherCarrier = pickedTwoLineShipment(perCarton);
        startPacking.handle(startPackingCommand(otherCarrier));
        PackingView first =
                packCartons.handle(packCommand(otherCarrier, nextId(), 1, "SHARED-1", null, line("SKU-A", 3)));

        // 這家要求每一箱各自的單號：第二箱不能再用，一次建兩箱也不能共用。
        assertThatThrownBy(() ->
                        packCartons.handle(packCommand(otherCarrier, nextId(), 1, "SHARED-1", null, line("SKU-B", 2))))
                .isInstanceOfSatisfying(
                        DomainRuleViolationException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(PackingErrorCode.TRACKING_NO_NOT_SHAREABLE));
        assertThatThrownBy(
                        () -> packCartons.handle(packCommand(otherCarrier, nextId(), 2, "TWO", null, line("SKU-B", 1))))
                .isInstanceOf(DomainRuleViolationException.class);
        assertThat(first.sharedTrackingNoAllowed()).isFalse();

        // 自己的車沒有物流單號。
        Shipment ownFleet = pickedTwoLineShipment();
        startPacking.handle(startPackingCommand(ownFleet));
        assertThatThrownBy(() -> packCartons.handle(packCommand(ownFleet, nextId(), 1, "ANY", null, line("SKU-A", 3))))
                .isInstanceOfSatisfying(
                        DomainRuleViolationException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(PackingErrorCode.TRACKING_NO_NOT_APPLICABLE));
    }

    @Test
    void removesCartonsWithAReasonAndKeepsThemOnRecord() {
        UUID sharing = carrier(new CarrierRequirements(false, true));
        Shipment shipment = pickedTwoLineShipment(sharing);
        startPacking.handle(startPackingCommand(shipment));
        PackingView packed = packCartons.handle(
                packCommand(shipment, nextId(), 1, "TRACK-9", null, line("SKU-A", 3), line("SKU-B", 2)));
        UUID cartonId = packed.cartons().getFirst().cartonId();

        assertThatThrownBy(() -> new RemoveCartonsCommand(shipment.id(), owners(), ANN, List.of(cartonId), " "))
                .isInstanceOf(IllegalArgumentException.class);

        RemoveCartonsCommand remove = new RemoveCartonsCommand(shipment.id(), owners(), ANN, List.of(cartonId), "裝錯箱型");
        PackingView removed = removeCartons.handle(remove);
        removeCartons.handle(remove);

        assertThat(removed.cartons()).singleElement().satisfies(carton -> {
            assertThat(carton.status()).isEqualTo("REMOVED");
            assertThat(carton.sequenceNo()).isNull();
            assertThat(carton.cartonCount()).isZero();
        });
        assertThat(removed.lines())
                .containsExactly(new PackingView.Line("SKU-A", 3, 0), new PackingView.Line("SKU-B", 2, 0));
        assertThat(packingStores.recordsOf(cartonId))
                .as("重送不會多一筆移除紀錄")
                .extracting(CartonRecord::type, CartonRecord::userId, CartonRecord::reason)
                .containsExactly(
                        tuple(CartonRecordType.PACKED, STAFF_ID, null), tuple(CartonRecordType.REMOVED, ANN, "裝錯箱型"));

        // 移除後，數量與物流單號都可以再用；箱號不會重複使用。
        PackingView repacked = packCartons.handle(
                packCommand(shipment, nextId(), 1, "TRACK-9", null, line("SKU-A", 3), line("SKU-B", 2)));
        assertThat(repacked.cartons())
                .extracting(PackingView.CartonView::cartonNo)
                .doesNotHaveDuplicates();
        assertThat(repacked.cartons())
                .extracting(PackingView.CartonView::status)
                .containsExactly("REMOVED", "PACKED");
        assertThat(completePacking.handle(completeCommand(shipment)).status()).isEqualTo("COMPLETED");

        // 完成後不能再移除或建箱。
        UUID keptId = repacked.cartons().getLast().cartonId();
        assertThatThrownBy(() -> removeCartons.handle(
                        new RemoveCartonsCommand(shipment.id(), owners(), ANN, List.of(keptId), "想重包")))
                .isInstanceOfSatisfying(
                        DomainConflictException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(PackingErrorCode.CLOSED));
    }

    @Test
    void repeatedPackingRequestsDoNotCreateCartonsOrRecordsTwice() {
        Shipment shipment = pickedTwoLineShipment();
        startPacking.handle(startPackingCommand(shipment));
        startPacking.handle(startPackingCommand(shipment));
        PackCartonsCommand pack = packCommand(shipment, nextId(), 1, null, null, line("SKU-A", 3), line("SKU-B", 2));

        packCartons.handle(pack);
        PackingView repeated = packCartons.handle(pack);

        assertThat(repeated.cartons()).hasSize(1);
        completePacking.handle(completeCommand(shipment));
        completePacking.handle(completeCommand(shipment));
        assertThat(records.typesOf(shipment.id()))
                .containsOnlyOnce(ShipmentRecordType.PACKING_STARTED, ShipmentRecordType.PACKED);
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.PACKED);
    }

    @Test
    void onlyAPickedShipmentCanStartPackingAndOnlyForItsOwners() {
        Shipment unpicked = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(unpicked);

        assertThatThrownBy(() -> startPacking.handle(startPackingCommand(unpicked)))
                .isInstanceOfSatisfying(
                        ApplicationConflictException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(PackingProcessErrorCode.NOT_AWAITING_PACKING));
        assertThatThrownBy(() -> packCartons.handle(packCommand(unpicked, nextId(), 1, null, null, line("SKU-A", 3))))
                .isInstanceOfSatisfying(
                        ApplicationConflictException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(PackingProcessErrorCode.NOT_STARTED));

        Shipment picked = pickedTwoLineShipment();
        assertThatThrownBy(() -> startPacking.handle(new StartPackingCommand(
                        picked.id(), AccessibleOwners.only(Set.of(nextId())), STAFF_ID, T0.plusSeconds(40))))
                .isInstanceOf(BusinessAccessDeniedException.class);
        assertThat(packingService.view(picked).status()).isEqualTo(PackingView.NOT_STARTED);
        assertThat(packingService.view(picked).lines())
                .as("還沒開始時，畫面看到的是目前揀到的數量")
                .containsExactly(new PackingView.Line("SKU-A", 3, 0), new PackingView.Line("SKU-B", 2, 0));
    }

    @Test
    void stopsPackingWhenCancellationIsRequestedAndCancelsTheCartonsWhenItCompletes() {
        Shipment shipment = pickedTwoLineShipment();
        startPacking.handle(startPackingCommand(shipment));
        PackingView packed = packCartons.handle(packCommand(shipment, nextId(), 1, null, null, line("SKU-A", 3)));
        UUID cartonId = packed.cartons().getFirst().cartonId();

        cancelShipment.handle(
                new CancelShipmentCommand(nextId(), shipment.id(), T0.plusSeconds(50), "customer request"));

        assertThat(packingService.view(shipment).stoppedByCancellation()).isTrue();
        assertThatThrownBy(() -> packCartons.handle(packCommand(shipment, nextId(), 1, null, null, line("SKU-B", 2))))
                .isInstanceOfSatisfying(
                        ApplicationConflictException.class,
                        exception -> assertThat(exception.errorCode())
                                .isEqualTo(PackingProcessErrorCode.STOPPED_BY_CANCELLATION));
        assertThatThrownBy(() -> completePacking.handle(completeCommand(shipment)))
                .isInstanceOf(ApplicationConflictException.class);

        findAllGoods(shipment);

        PackingView cancelled = packingService.view(shipment);
        assertThat(cancelled.status()).isEqualTo("CANCELLED");
        assertThat(cancelled.cartons())
                .singleElement()
                .satisfies(carton -> assertThat(carton.status()).isEqualTo("CANCELLED"));
        assertThat(packingStores.recordsOf(cartonId))
                .extracting(CartonRecord::type, CartonRecord::userId)
                .containsExactly(tuple(CartonRecordType.PACKED, STAFF_ID), tuple(CartonRecordType.CANCELLED, null));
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

        packInOneCarton(shipment, T0.plusSeconds(40));
        packInOneCarton(shipment, T0.plusSeconds(40));

        StageShipmentCommand stage = new StageShipmentCommand(shipment.id(), T0.plusSeconds(50), null);
        stageShipment.handle(stage);
        stageShipment.handle(stage);

        HandOverShipmentCommand handover = new HandOverShipmentCommand(shipment.id(), T0.plusSeconds(60), null);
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
                        ShipmentRecordType.PACKING_STARTED,
                        ShipmentRecordType.PACKED,
                        ShipmentRecordType.STAGED,
                        ShipmentRecordType.HANDED_OVER);
    }

    @Test
    void rejectsCancellationAfterCustodyHandover() {
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        releaseWithLocations(shipment);
        confirmAllPickTasks(shipment);
        packInOneCarton(shipment, T0.plusSeconds(40));
        stageShipment.handle(new StageShipmentCommand(shipment.id(), T0.plusSeconds(50), null));
        handOverShipment.handle(new HandOverShipmentCommand(shipment.id(), T0.plusSeconds(60), null));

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
                null,
                confirmedAt);
    }

    private void confirmAllPickTasks(Shipment shipment) {
        for (int index = 0; index < pickingWork(shipment).pickTasks().size(); index++) {
            var task = pickingWork(shipment).pickTasks().get(index);
            confirmPick.handle(pickCommand(task, T0.plusSeconds(20 + index)));
        }
    }

    private UUID carrier(CarrierRequirements requirements) {
        UUID carrierId = nextId();
        carrierRequirements.put(carrierId, requirements);
        return carrierId;
    }

    private Shipment pickedTwoLineShipment() {
        return pickedTwoLineShipment(null);
    }

    /** 兩個商品（SKU-A 3 件、SKU-B 2 件）都揀完、等待包裝的出貨單。 */
    private Shipment pickedTwoLineShipment(UUID carrierId) {
        nextCarrierId = carrierId;
        Shipment shipment = createTwoLineShipment(70, T0.plusSeconds(3_600));
        nextCarrierId = null;
        releaseWithLocations(shipment);
        confirmAllPickTasks(shipment);
        return shipment;
    }

    private Shipment pickedShipment(MovementLine... lines) {
        CreateShipmentResult result = createShipment.handle(new CreateShipmentCommand(
                nextId(), nextId(), nextId(), OWNER_ID, FACILITY_ID, List.of(lines), T0.plusSeconds(3_600), 70, T0));
        Shipment shipment = shipmentRepository.findById(result.shipmentId()).orElseThrow();
        releaseWithLocations(shipment);
        confirmAllPickTasks(shipment);
        return shipment;
    }

    private StartPackingCommand startPackingCommand(Shipment shipment) {
        return new StartPackingCommand(shipment.id(), owners(), STAFF_ID, T0.plusSeconds(40));
    }

    private CompletePackingCommand completeCommand(Shipment shipment) {
        return new CompletePackingCommand(shipment.id(), owners(), STAFF_ID, T0.plusSeconds(45));
    }

    private PackCartonsCommand packCommand(
            Shipment shipment,
            UUID requestId,
            int cartonCount,
            String trackingNo,
            Integer weightGrams,
            PackCartonsCommand.Line... lines) {
        return new PackCartonsCommand(
                shipment.id(),
                owners(),
                STAFF_ID,
                requestId,
                cartonCount,
                List.of(lines),
                trackingNo,
                weightGrams,
                T0.plusSeconds(42));
    }

    private static PackCartonsCommand.Line line(String skuCode, int quantity) {
        return new PackCartonsCommand.Line(skuCode, quantity);
    }

    /** 開始包裝、把揀到的全部裝成一箱、完成包裝；重複呼叫不會多一箱。 */
    private void packInOneCarton(Shipment shipment, Instant at) {
        PackingView packing = startPacking.handle(new StartPackingCommand(shipment.id(), owners(), STAFF_ID, at));
        packCartons.handle(new PackCartonsCommand(
                shipment.id(),
                owners(),
                STAFF_ID,
                shipment.id(),
                1,
                packing.lines().stream()
                        .map(line -> new PackCartonsCommand.Line(line.skuCode(), line.pickedQuantity()))
                        .toList(),
                null,
                null,
                at));
        completePacking.handle(new CompletePackingCommand(shipment.id(), owners(), STAFF_ID, at));
    }

    private static AccessibleOwners owners() {
        return AccessibleOwners.all();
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

            @Override
            public LocalDate dateOf(Instant instant) {
                return LocalDate.ofInstant(instant, ZoneOffset.UTC);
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
    private void cancel(Shipment shipment, int seconds) {
        cancelShipment.handle(
                new CancelShipmentCommand(nextId(), shipment.id(), T0.plusSeconds(seconds), "customer request"));
    }

    private void findAllGoods(Shipment shipment) {
        PutbackWork work = putbackStores.workOf(shipment.id()).orElseThrow();
        confirmGoodsFound.handle(new ConfirmGoodsFoundCommand(
                work.id(),
                AccessibleOwners.all(),
                STAFF_ID,
                work.lines().stream()
                        .map(line -> new FoundGoods(line.pickTaskId(), line.pickedQuantity(), null))
                        .toList(),
                T0.plusSeconds(60)));
    }

    private static ConfirmGoodsFoundCommand foundCommand(PutbackWork work, int quantity, String reason) {
        return new ConfirmGoodsFoundCommand(
                work.id(),
                AccessibleOwners.all(),
                STAFF_ID,
                List.of(new FoundGoods(work.lines().getFirst().pickTaskId(), quantity, reason)),
                T0.plusSeconds(60));
    }

    private PutBackGoodsCommand putBackCommand(PutbackWork work, UUID locationId, int quantity) {
        PutbackLine line = work.lines().getFirst();
        return new PutBackGoodsCommand(
                work.id(),
                AccessibleOwners.all(),
                STAFF_ID,
                nextId(),
                line.pickTaskId(),
                locationId,
                line.skuCode(),
                quantity,
                null,
                T0.plusSeconds(70));
    }

    private ShipmentCancelledIntegrationEvent cancelledEvent() {
        List<ShipmentCancelledIntegrationEvent> events = publications.stream()
                .map(IntegrationEventPublication::event)
                .filter(ShipmentCancelledIntegrationEvent.class::isInstance)
                .map(ShipmentCancelledIntegrationEvent.class::cast)
                .toList();
        assertThat(events).hasSize(1);
        return events.getFirst();
    }

    private final class InMemoryPickingQueueStore implements PickingQueueStore {

        @Override
        public void serializeClaimsOf(UUID pickerId) {}

        @Override
        public Optional<UUID> findUnfinishedWorkId(UUID pickerId, UUID facilityId) {
            return pickingWorkStore.all().stream()
                    .filter(work -> work.status() == PickingWorkStatus.IN_PROGRESS)
                    .filter(work -> work.isHeldBy(pickerId))
                    .map(PickingWork::id)
                    .findFirst();
        }

        @Override
        public Optional<UUID> findStoppedWorkId(UUID pickerId, UUID facilityId) {
            return pickingWorkStore.all().stream()
                    .filter(work -> work.status() == PickingWorkStatus.CANCELLED)
                    .filter(work -> Objects.equals(work.pickerId(), pickerId))
                    .filter(work ->
                            work.pickTasks().stream().anyMatch(task -> task.status() == PickTaskStatus.CANCELLED))
                    .filter(work -> shipmentRepository
                            .findById(work.shipmentId())
                            .filter(shipment -> shipment.status() == ShipmentStatus.CANCELLING)
                            .isPresent())
                    .map(PickingWork::id)
                    .findFirst();
        }

        @Override
        public Optional<UUID> lockNextAvailableWorkId(UUID facilityId, AccessibleOwners owners) {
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
