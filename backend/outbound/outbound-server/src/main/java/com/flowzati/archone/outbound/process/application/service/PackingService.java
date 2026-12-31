package com.flowzati.archone.outbound.process.application.service;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.packing.application.store.CartonStore;
import com.flowzati.archone.outbound.packing.application.store.PackingCarrierSourceStore;
import com.flowzati.archone.outbound.packing.application.store.PackingWorkStore;
import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.packing.domain.aggregate.PackingWork;
import com.flowzati.archone.outbound.packing.domain.enums.PackingWorkStatus;
import com.flowzati.archone.outbound.packing.domain.valueobject.CarrierRequirements;
import com.flowzati.archone.outbound.packing.domain.valueobject.PackingLine;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.process.application.enums.PackingProcessErrorCode;
import com.flowzati.archone.outbound.process.application.result.PackingView;
import com.flowzati.archone.outbound.shipment.application.enums.ShipmentApplicationErrorCode;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** 包裝的每個動作共用的步驟：找出貨單並檢查權限、取消時攔下、鎖住包裝工作，以及組出畫面要看的內容。 */
@Service
public class PackingService {

    private final ShipmentStore shipmentStore;
    private final PickingWorkStore pickingWorkStore;
    private final PackingWorkStore packingWorkStore;
    private final CartonStore cartonStore;
    private final PackingCarrierSourceStore packingCarrierSourceStore;

    public PackingService(
            ShipmentStore shipmentStore,
            PickingWorkStore pickingWorkStore,
            PackingWorkStore packingWorkStore,
            CartonStore cartonStore,
            PackingCarrierSourceStore packingCarrierSourceStore) {
        this.shipmentStore = shipmentStore;
        this.pickingWorkStore = pickingWorkStore;
        this.packingWorkStore = packingWorkStore;
        this.cartonStore = cartonStore;
        this.packingCarrierSourceStore = packingCarrierSourceStore;
    }

    public Shipment requireShipment(UUID shipmentId, AccessibleOwners owners) {
        Shipment shipment = shipmentStore
                .findById(shipmentId)
                .orElseThrow(() -> new NotFoundException(
                        ShipmentApplicationErrorCode.SHIPMENT_NOT_FOUND, "Shipment not found: " + shipmentId));
        owners.requireAccess(shipment.ownerId());
        return shipment;
    }

    public void requireNotStoppedByCancellation(Shipment shipment) {
        if (shipment.isStoppedByCancellation()) {
            throw new ApplicationConflictException(
                    PackingProcessErrorCode.STOPPED_BY_CANCELLATION,
                    "Shipment cancellation was requested; packing stopped: " + shipment.id());
        }
    }

    /** 鎖住已經開始的包裝工作，直到交易結束；同一張單的建箱、移除與完成一次只處理一個。 */
    public PackingWork lockStartedWork(Shipment shipment) {
        return packingWorkStore
                .lockByShipmentId(shipment.id())
                .orElseThrow(() -> new ApplicationConflictException(
                        PackingProcessErrorCode.NOT_STARTED, "Packing has not started: " + shipment.id()));
    }

    /** 這張出貨單的物流商對箱子的要求；自己的車與貨主自取沒有要求。 */
    public CarrierRequirements requirementsOf(Shipment shipment) {
        if (shipment.carrierId() == null) {
            return CarrierRequirements.NONE;
        }
        return packingCarrierSourceStore
                .findByCarrierId(shipment.carrierId())
                .orElseThrow(() -> new IllegalStateException("Carrier not found: " + shipment.carrierId()));
    }

    /** 每個商品揀到的數量，依商品排序；還沒有揀貨工作時是空的。 */
    public List<PackingLine> pickedLines(UUID shipmentId) {
        Map<String, Integer> picked = new TreeMap<>();
        pickingWorkStore.findByShipmentId(shipmentId).map(PickingWork::pickTasks).orElse(List.of()).stream()
                .filter(task -> task.pickedQuantity() > 0)
                .forEach(task -> picked.merge(task.skuCode(), task.pickedQuantity(), Integer::sum));
        return picked.entrySet().stream()
                .map(entry -> new PackingLine(entry.getKey(), entry.getValue()))
                .toList();
    }

    /** 開始、建箱、移除、完成與重新整理都回傳同樣的內容。 */
    public PackingView view(Shipment shipment) {
        Optional<PackingWork> work = packingWorkStore.findByShipmentId(shipment.id());
        List<Carton> cartons = work.isPresent() ? cartonStore.findByShipmentId(shipment.id()) : List.of();
        CarrierRequirements requirements = requirementsOf(shipment);
        return PackingView.from(
                shipment,
                work.orElse(null),
                work.map(PackingWork::lines).orElseGet(() -> pickedLines(shipment.id())),
                cartons,
                requirements,
                work.filter(candidate -> candidate.status() == PackingWorkStatus.IN_PROGRESS)
                        .map(candidate -> candidate.problems(cartons, requirements))
                        .orElse(List.of()));
    }
}
