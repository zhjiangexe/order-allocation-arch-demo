package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.loading.application.enums.OutboundLoadErrorCode;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadRecordStore;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadStore;
import com.flowzati.archone.outbound.loading.domain.aggregate.OutboundLoad;
import com.flowzati.archone.outbound.packing.application.store.CartonStore;
import com.flowzati.archone.outbound.packing.application.store.PackingWorkStore;
import com.flowzati.archone.outbound.process.application.enums.LoadShipmentErrorCode;
import com.flowzati.archone.outbound.process.application.invocation.RemoveShipmentFromLoadCommand;
import com.flowzati.archone.outbound.process.application.service.PackingService;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 把排錯的出貨單移出班車，要寫原因；之後可以排到別班車。
 *
 * <p>已經有箱子放到門口的單不能移出，除非訂單取消了：這時移出代表已經把門口的箱子拿走。
 */
@Service
public class RemoveShipmentFromLoadUsecase {

    private final PackingService packingService;
    private final PackingWorkStore packingWorkStore;
    private final CartonStore cartonStore;
    private final OutboundLoadStore outboundLoadStore;
    private final OutboundLoadRecordStore outboundLoadRecordStore;

    public RemoveShipmentFromLoadUsecase(
            PackingService packingService,
            PackingWorkStore packingWorkStore,
            CartonStore cartonStore,
            OutboundLoadStore outboundLoadStore,
            OutboundLoadRecordStore outboundLoadRecordStore) {
        this.packingService = packingService;
        this.packingWorkStore = packingWorkStore;
        this.cartonStore = cartonStore;
        this.outboundLoadStore = outboundLoadStore;
        this.outboundLoadRecordStore = outboundLoadRecordStore;
    }

    @Transactional
    public void handle(RemoveShipmentFromLoadCommand command) {
        // 與掃箱子的順序相同：先鎖包裝工作，再鎖班車。
        packingWorkStore.lockByShipmentId(command.shipmentId());
        OutboundLoad load = outboundLoadStore
                .findByIdForUpdate(command.facilityId(), command.loadId())
                .orElseThrow(() -> new NotFoundException(
                        OutboundLoadErrorCode.NOT_FOUND, "Outbound load not found: " + command.loadId()));
        Shipment shipment = packingService.requireShipment(command.shipmentId(), command.owners());
        if (!load.removeShipment(shipment.id())) {
            throw new ApplicationConflictException(
                    LoadShipmentErrorCode.SHIPMENT_NOT_ON_LOAD, "Shipment is not on this load: " + shipment.id());
        }
        boolean cartonAtDoor = cartonStore.findByShipmentId(shipment.id()).stream()
                .anyMatch(carton -> carton.isPacked() && carton.dockDoorId() != null);
        if (cartonAtDoor && !shipment.isStoppedByCancellation()) {
            throw new ApplicationConflictException(
                    LoadShipmentErrorCode.SHIPMENT_HAS_STAGED_CARTONS,
                    "Cartons of the shipment are already at a dock door: " + shipment.id());
        }
        outboundLoadStore.save(load);
        outboundLoadRecordStore.save(
                load.shipmentRemovedRecord(shipment.id(), command.reason(), command.removedAt(), command.userId()));
    }
}
