package com.flowzati.archone.outbound.process.application.service;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadStore;
import com.flowzati.archone.outbound.loading.domain.aggregate.OutboundLoad;
import com.flowzati.archone.outbound.loading.domain.enums.OutboundLoadErrorCode;
import com.flowzati.archone.outbound.packing.application.store.CartonStore;
import com.flowzati.archone.outbound.packing.application.store.PackingWorkStore;
import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.packing.domain.aggregate.PackingWork;
import com.flowzati.archone.outbound.packing.domain.enums.CartonStatus;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.process.application.policy.LoadingCheckPolicy;
import com.flowzati.archone.outbound.process.application.policy.LoadingCheckPolicy.Subject;
import com.flowzati.archone.outbound.process.application.result.LoadingProblem;
import com.flowzati.archone.outbound.process.application.result.ShipmentLoadingProblems;
import com.flowzati.archone.outbound.process.application.store.ShortDatedGoodsStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** 上車、停止加箱與交接共用的步驟：鎖住班車、收集檢查需要的資料、跑完所有檢查。 */
@Service
public class LoadingService {

    private final PackingService packingService;
    private final OutboundLoadStore outboundLoadStore;
    private final PickingWorkStore pickingWorkStore;
    private final PackingWorkStore packingWorkStore;
    private final CartonStore cartonStore;
    private final ShortDatedGoodsStore shortDatedGoodsStore;
    private final BusinessClock clock;

    public LoadingService(
            PackingService packingService,
            OutboundLoadStore outboundLoadStore,
            PickingWorkStore pickingWorkStore,
            PackingWorkStore packingWorkStore,
            CartonStore cartonStore,
            ShortDatedGoodsStore shortDatedGoodsStore,
            BusinessClock clock) {
        this.packingService = packingService;
        this.outboundLoadStore = outboundLoadStore;
        this.pickingWorkStore = pickingWorkStore;
        this.packingWorkStore = packingWorkStore;
        this.cartonStore = cartonStore;
        this.shortDatedGoodsStore = shortDatedGoodsStore;
        this.clock = clock;
    }

    public OutboundLoad lockLoad(UUID facilityId, UUID loadId) {
        return outboundLoadStore
                .findByIdForUpdate(facilityId, loadId)
                .orElseThrow(() ->
                        new NotFoundException(OutboundLoadErrorCode.NOT_FOUND, "Outbound load not found: " + loadId));
    }

    /** 搬這張單的箱子上車之前，要解決的所有問題。 */
    public List<LoadingProblem> problemsBeforeLoading(Shipment shipment, OutboundLoad load, List<Carton> cartons) {
        return LoadingCheckPolicy.beforeLoading(subject(shipment, load, cartons));
    }

    /**
     * 這班車要交接的出貨單，依貨主單號排序，並附上各自的問題。
     *
     * <p>不包含取消了、箱子也不在門口或車上的單：畫面上同樣不列出，沒有要處理的事。
     */
    public List<DepartingShipment> departingShipments(OutboundLoad load, AccessibleOwners owners) {
        return load.shipmentIds().stream()
                .map(shipmentId -> departing(packingService.requireShipment(shipmentId, owners), load))
                .flatMap(Optional::stream)
                .sorted(Comparator.comparing(departing -> departing.shipment().externalOrderNo()))
                .toList();
    }

    private Optional<DepartingShipment> departing(Shipment shipment, OutboundLoad load) {
        List<Carton> cartons = cartonStore.findByShipmentId(shipment.id()).stream()
                .filter(carton -> carton.status() != CartonStatus.REMOVED)
                .toList();
        boolean nothingToHandle = shipment.isStoppedByCancellation()
                && cartons.stream().noneMatch(carton -> carton.isLoaded() || carton.dockDoorId() != null);
        if (nothingToHandle || shipment.status() == ShipmentStatus.HANDED_OVER_TO_CARRIER) {
            return Optional.empty();
        }
        return Optional.of(new DepartingShipment(
                shipment, cartons, LoadingCheckPolicy.beforeDeparture(subject(shipment, load, cartons))));
    }

    private Subject subject(Shipment shipment, OutboundLoad load, List<Carton> cartons) {
        return new Subject(
                shipment,
                load.details().dockDoorId(),
                cartons,
                packingWorkStore
                        .findByShipmentId(shipment.id())
                        .map(PackingWork::lines)
                        .orElse(List.of()),
                pickingWorkStore
                        .findByShipmentId(shipment.id())
                        .map(PickingWork::pickTasks)
                        .orElse(List.of()),
                shortDatedGoodsStore.findAwaitingOwner(shipment.id(), clock.today()),
                cartonStore.findTrackingNosUsedByOtherShipments(shipment.id()),
                clock.today());
    }

    /** 有問題的出貨單；沒有問題時是空的。 */
    public static List<ShipmentLoadingProblems> blocked(List<DepartingShipment> shipments) {
        return shipments.stream()
                .filter(departing -> !departing.problems().isEmpty())
                .map(departing -> new ShipmentLoadingProblems(
                        departing.shipment().id(), departing.shipment().externalOrderNo(), departing.problems()))
                .toList();
    }

    /** @param cartons 還在的箱子，不含移除的 */
    public record DepartingShipment(Shipment shipment, List<Carton> cartons, List<LoadingProblem> problems) {}
}
