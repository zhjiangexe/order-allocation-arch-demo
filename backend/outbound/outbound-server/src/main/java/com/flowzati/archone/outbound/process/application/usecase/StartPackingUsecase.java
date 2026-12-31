package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.outbound.packing.application.store.PackingWorkStore;
import com.flowzati.archone.outbound.packing.domain.aggregate.PackingWork;
import com.flowzati.archone.outbound.process.application.enums.PackingProcessErrorCode;
import com.flowzati.archone.outbound.process.application.invocation.StartPackingCommand;
import com.flowzati.archone.outbound.process.application.result.PackingView;
import com.flowzati.archone.outbound.process.application.service.PackingService;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 開始包裝一張已經揀完的出貨單，並記下要裝的內容（揀到的數量）；人員與模擬作業共用。
 *
 * <p>已經開始的單再按一次，直接回傳目前的內容，不會多一筆紀錄。
 */
@Service
public class StartPackingUsecase {

    private final PackingService packingService;
    private final PackingWorkStore packingWorkStore;
    private final ShipmentStore shipmentStore;
    private final ShipmentRecordStore shipmentRecordStore;

    public StartPackingUsecase(
            PackingService packingService,
            PackingWorkStore packingWorkStore,
            ShipmentStore shipmentStore,
            ShipmentRecordStore shipmentRecordStore) {
        this.packingService = packingService;
        this.packingWorkStore = packingWorkStore;
        this.shipmentStore = shipmentStore;
        this.shipmentRecordStore = shipmentRecordStore;
    }

    @Transactional
    public PackingView handle(StartPackingCommand command) {
        Shipment shipment = packingService.requireShipment(command.shipmentId(), command.owners());
        if (packingWorkStore.findByShipmentId(shipment.id()).isPresent()) {
            return packingService.view(shipment);
        }
        packingService.requireNotStoppedByCancellation(shipment);
        if (!shipment.isAwaitingPacking()) {
            throw new ApplicationConflictException(
                    PackingProcessErrorCode.NOT_AWAITING_PACKING,
                    "Only a picked Shipment can start packing, was " + shipment.status());
        }
        packingWorkStore.save(PackingWork.start(
                IdGenerator.nextId(),
                shipment.id(),
                packingService.pickedLines(shipment.id()),
                command.userId(),
                command.startedAt()));
        shipment.recordPackingStarted(command.startedAt());
        shipmentStore.save(shipment);
        shipmentRecordStore.save(
                ShipmentRecord.by(shipment.id(), ShipmentRecordType.PACKING_STARTED, command.userId()));
        return packingService.view(shipment);
    }
}
