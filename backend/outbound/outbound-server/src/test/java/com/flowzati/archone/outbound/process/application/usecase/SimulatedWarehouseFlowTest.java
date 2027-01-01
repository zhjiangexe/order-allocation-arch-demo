package com.flowzati.archone.outbound.process.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.flowzati.archone.contracts.outbound.v1.PutbackConfirmedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentHandedOverIntegrationEvent;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.messaging.events.IntegrationEventPublication;
import com.flowzati.archone.outbound.packing.domain.valueobject.CartonLine;
import com.flowzati.archone.outbound.picking.application.invocation.ConfirmPickCommand;
import com.flowzati.archone.outbound.picking.application.invocation.StartPickingWorkCommand;
import com.flowzati.archone.outbound.picking.application.usecase.ConfirmPickUsecase;
import com.flowzati.archone.outbound.picking.application.usecase.StartPickingWorkUsecase;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.picking.domain.enums.PickTaskStatus;
import com.flowzati.archone.outbound.process.application.invocation.CreatePickingWorkCommand;
import com.flowzati.archone.outbound.process.application.invocation.SimulatePickingToHandoverCommand;
import com.flowzati.archone.outbound.process.application.invocation.SimulatePutbackCommand;
import com.flowzati.archone.outbound.process.application.invocation.SimulateWaveReleaseCommand;
import com.flowzati.archone.outbound.process.application.service.PackingService;
import com.flowzati.archone.outbound.process.application.service.PutbackService;
import com.flowzati.archone.outbound.putback.infrastructure.messaging.PutbackConfirmedIntegrationEventAdapter;
import com.flowzati.archone.outbound.putback.infrastructure.messaging.UnreturnedGoodsReportedIntegrationEventAdapter;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentCancellationStarted;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentReleased;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.application.usecase.CompleteShipmentCancellationUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.HandOverShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.StageShipmentUsecase;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipTo;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentLine;
import com.flowzati.archone.outbound.shipment.infrastructure.messaging.ShipmentCancelledIntegrationEventAdapter;
import com.flowzati.archone.outbound.shipment.infrastructure.messaging.ShipmentHandedOverIntegrationEventAdapter;
import com.flowzati.archone.outbound.testsupport.InMemoryOutboundSettingsStore;
import com.flowzati.archone.outbound.testsupport.InMemoryPackingStores;
import com.flowzati.archone.outbound.testsupport.InMemoryPickingWorkStore;
import com.flowzati.archone.outbound.testsupport.InMemoryPutbackStores;
import com.flowzati.archone.outbound.testsupport.InMemoryShipmentRecordStore;
import com.flowzati.archone.outbound.testsupport.SynchronousOutboundDomainEvents;
import com.flowzati.archone.outbound.wave.application.store.WaveStore;
import com.flowzati.archone.outbound.wave.application.usecase.ReleaseWaveUsecase;
import com.flowzati.archone.outbound.wave.domain.aggregate.Wave;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class SimulatedWarehouseFlowTest {

    private static final Instant CREATED_AT = Instant.parse("2026-08-20T01:00:00Z");
    private static final Instant PROCESSED_AT = CREATED_AT.plusSeconds(10);

    private final AtomicLong sequence = new AtomicLong(100);
    private final InMemoryShipmentStore shipmentRepository = new InMemoryShipmentStore();
    private final InMemoryWaveStore waveRepository = new InMemoryWaveStore();
    private final InMemoryPickingWorkStore pickingWorkStore = new InMemoryPickingWorkStore();
    private final InMemoryPackingStores packingStores = new InMemoryPackingStores();
    private final InMemoryPutbackStores putbackStores = new InMemoryPutbackStores();
    private final InMemoryShipmentRecordStore records = new InMemoryShipmentRecordStore();
    private final List<IntegrationEventPublication> publications = new java.util.ArrayList<>();
    private final List<ShipmentReleased> released = new java.util.ArrayList<>();
    private final SynchronousOutboundDomainEvents domainEvents = new SynchronousOutboundDomainEvents(
            shipmentRepository,
            new InMemoryOutboundSettingsStore(),
            records,
            pickingWorkStore,
            packingStores,
            putbackStores,
            new ShipmentCancelledIntegrationEventAdapter(publications::add),
            released::add);
    private final ReleaseWaveUsecase releaseWaveUsecase =
            new ReleaseWaveUsecase(waveRepository, shipmentRepository, domainEvents);
    private final ConfirmPickUsecase confirmPickUsecase = new ConfirmPickUsecase(pickingWorkStore, domainEvents);
    private final PackingService packingService = new PackingService(
            shipmentRepository,
            pickingWorkStore,
            packingStores.works(),
            packingStores.cartons(),
            carrierId -> Optional.empty());
    private final StageShipmentUsecase stageShipmentUsecase = new StageShipmentUsecase(shipmentRepository, records);
    private final HandOverShipmentUsecase handOverShipmentUsecase = new HandOverShipmentUsecase(
            shipmentRepository, records, new ShipmentHandedOverIntegrationEventAdapter(publications::add));
    private final SimulateWaveReleaseUsecase releaseSimulation =
            new SimulateWaveReleaseUsecase(shipmentRepository, releaseWaveUsecase);
    private final CreatePickingWorkUsecase createPickingWork =
            new CreatePickingWorkUsecase(shipmentRepository, pickingWorkStore);
    private final SimulatePickingToHandoverUsecase pickingSimulation = new SimulatePickingToHandoverUsecase(
            pickingWorkStore,
            new StartPickingWorkUsecase(pickingWorkStore, domainEvents),
            confirmPickUsecase,
            new StartPackingUsecase(packingService, packingStores.works(), shipmentRepository, records),
            new PackCartonsUsecase(packingService, packingStores.cartons(), packingStores.records()),
            new CompletePackingUsecase(
                    packingService, packingStores.works(), packingStores.cartons(), shipmentRepository, records),
            stageShipmentUsecase,
            handOverShipmentUsecase);
    private final PutbackService putbackService =
            new PutbackService(putbackStores.works(), putbackStores.recordStore(), shipmentRepository, records);
    private final SimulatePutbackUsecase putbackSimulation = new SimulatePutbackUsecase(
            putbackStores.works(),
            putbackService,
            new ConfirmGoodsFoundUsecase(
                    putbackService,
                    putbackStores.works(),
                    putbackStores.recordStore(),
                    pickingWorkStore,
                    records,
                    new CompleteShipmentCancellationUsecase(
                            shipmentRepository,
                            records,
                            new ShipmentCancelledIntegrationEventAdapter(publications::add),
                            domainEvents),
                    new UnreturnedGoodsReportedIntegrationEventAdapter(publications::add),
                    putbackStores.views()),
            new PutBackGoodsUsecase(
                    putbackService,
                    (facilityId, locationId) -> true,
                    new PutbackConfirmedIntegrationEventAdapter(publications::add),
                    putbackStores.views()));

    @Test
    void stopsAfterReleaseUntilLocationsAreAssigned() {
        Shipment shipment = createdShipment();
        shipmentRepository.save(shipment);

        assertThat(release(shipment)).isTrue();

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.RELEASED);
        assertThat(released).hasSize(1);
        // 模擬的放行跟人放行一樣留下一個波次，操作的人是系統。
        assertThat(waveRepository.waves.values()).singleElement().satisfies(wave -> {
            assertThat(wave.id()).isEqualTo(shipment.waveId());
            assertThat(wave.shipmentIds()).containsExactly(shipment.id());
            assertThat(wave.releasedBy()).isNull();
        });
        assertThat(pickingWorkStore.findShipmentIdsWithOpenWork(10)).isEmpty();

        assignLocations(shipment);
        assertThat(pickingWorkStore.findShipmentIdsWithOpenWork(10)).containsExactly(shipment.id());

        assertThat(pick(shipment)).isTrue();

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.HANDED_OVER_TO_CARRIER);
        assertThat(pickingWorkStore.findShipmentIdsWithOpenWork(10)).isEmpty();
        assertThat(pickingWorkStore.findByShipmentId(shipment.id()))
                .hasValueSatisfying(work -> assertThat(work.pickTasks())
                        .hasSize(2)
                        .allMatch(task -> task.status() == PickTaskStatus.PICKED));
        // 模擬把揀到的全部裝成一箱，操作的人是系統，重量是固定值。
        assertThat(packingStores.cartonsOf(shipment.id())).singleElement().satisfies(carton -> {
            assertThat(carton.lines())
                    .containsExactlyInAnyOrder(new CartonLine("SKU-A", 3), new CartonLine("SKU-B", 2));
            assertThat(carton.packedBy()).isNull();
            assertThat(carton.weightGrams()).isEqualTo(1_000);
        });
        assertThat(publications)
                .singleElement()
                .satisfies(publication ->
                        assertThat(publication.event()).isInstanceOf(ShipmentHandedOverIntegrationEvent.class));
    }

    @Test
    void treatsARepeatedOrCancelledShipmentAsANoOp() {
        Shipment completed = createdShipment();
        shipmentRepository.save(completed);
        release(completed);
        assertThat(release(completed)).isFalse();
        assignLocations(completed);
        pick(completed);

        assertThat(pick(completed)).isFalse();
        assertThat(publications).hasSize(1);

        Shipment cancelled = createdShipment();
        cancelled.cancel(
                IdGenerator.nextId(), CREATED_AT.plusSeconds(5), "customer request", CREATED_AT.plusSeconds(6));
        shipmentRepository.save(cancelled);

        assertThat(release(cancelled)).isFalse();
        assertThat(cancelled.status()).isEqualTo(ShipmentStatus.CANCELLED);
    }

    @Test
    void putsEverythingBackWhereItCameFromWhenPickingWasInterrupted() {
        Shipment shipment = createdShipment();
        shipmentRepository.save(shipment);
        release(shipment);
        assignLocations(shipment);
        PickingWork work = pickingWorkStore.findByShipmentId(shipment.id()).orElseThrow();
        new StartPickingWorkUsecase(pickingWorkStore, domainEvents)
                .handle(new StartPickingWorkCommand(work.id(), null, PROCESSED_AT));
        var picked = work.pickTasks().getFirst();
        confirmPickUsecase.handle(new ConfirmPickCommand(
                picked.id(),
                null,
                picked.sourceLocationId(),
                picked.skuCode(),
                picked.requestedQuantity(),
                true,
                null,
                null,
                null,
                PROCESSED_AT));
        shipment.cancel(IdGenerator.nextId(), PROCESSED_AT, "customer request", PROCESSED_AT);
        domainEvents.publish(
                new ShipmentCancellationStarted(shipment.id(), shipment.cancellationRequestId(), PROCESSED_AT));

        putbackSimulation.handle(new SimulatePutbackCommand(shipment.id(), PROCESSED_AT));

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CANCELLED);
        assertThat(putbackStores.workOf(shipment.id()))
                .hasValueSatisfying(
                        finished -> assertThat(finished.isCompleted()).isTrue());
        assertThat(publications.getLast().event())
                .isInstanceOfSatisfying(PutbackConfirmedIntegrationEvent.class, event -> {
                    assertThat(event.getLocationId()).isEqualTo(picked.sourceLocationId());
                    assertThat(event.getQuantity()).isEqualTo(picked.requestedQuantity());
                    assertThat(event.getPutBackBy()).isNull();
                });
    }

    private boolean release(Shipment shipment) {
        return releaseSimulation.handle(new SimulateWaveReleaseCommand(shipment.id(), PROCESSED_AT));
    }

    private boolean pick(Shipment shipment) {
        return pickingSimulation.handle(new SimulatePickingToHandoverCommand(shipment.id(), PROCESSED_AT));
    }

    private void assignLocations(Shipment shipment) {
        createPickingWork.execute(new CreatePickingWorkCommand(
                shipment.stockOperationId(),
                shipment.waveId(),
                shipment.lines().stream()
                        .map(line -> new CreatePickingWorkCommand.Pick(
                                line.orderLineId(), line.moveId(), line.skuCode(), nextId(), line.quantity()))
                        .toList()));
    }

    private Shipment createdShipment() {
        Shipment shipment = Shipment.create(
                nextId(),
                nextId(),
                nextId(),
                "SO-1",
                DeliveryMethod.OWN_FLEET,
                null,
                new ShipTo("100", "台北市測試路 1 號"),
                nextId(),
                nextId(),
                List.of(
                        new ShipmentLine(nextId(), nextId(), "SKU-A", 3, null),
                        new ShipmentLine(nextId(), nextId(), "SKU-B", 2, null)),
                CREATED_AT.plusSeconds(3_600),
                80,
                CREATED_AT);
        return shipment;
    }

    private UUID nextId() {
        return new UUID(0, sequence.incrementAndGet());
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
