package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.outbound.dispatch.application.store.ShipmentDispatchStore;
import com.flowzati.archone.outbound.dispatch.domain.aggregate.ShipmentDispatch;
import com.flowzati.archone.outbound.packing.application.store.CartonStore;
import com.flowzati.archone.outbound.packing.application.store.PackingWorkStore;
import com.flowzati.archone.outbound.packing.domain.aggregate.PackingWork;
import com.flowzati.archone.outbound.packing.domain.enums.PackingWorkStatus;
import com.flowzati.archone.outbound.process.application.invocation.CompletePackingCommand;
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
 * 完成包裝；人員與模擬作業共用。
 *
 * <p>各商品的裝箱數量必須等於揀到的數量，物流商要求的重量與物流單號也要符合，否則拒絕；還有哪些問題由包裝畫面一次列出。
 * 完成後出貨單變成已包裝，並建立出庫作業等待集貨。已經完成的單再送一次，直接回傳目前的內容。
 */
@Service
public class CompletePackingUsecase {

    private final PackingService packingService;
    private final PackingWorkStore packingWorkStore;
    private final CartonStore cartonStore;
    private final ShipmentStore shipmentStore;
    private final ShipmentRecordStore shipmentRecordStore;
    private final ShipmentDispatchStore shipmentDispatchStore;

    public CompletePackingUsecase(
            PackingService packingService,
            PackingWorkStore packingWorkStore,
            CartonStore cartonStore,
            ShipmentStore shipmentStore,
            ShipmentRecordStore shipmentRecordStore,
            ShipmentDispatchStore shipmentDispatchStore) {
        this.packingService = packingService;
        this.packingWorkStore = packingWorkStore;
        this.cartonStore = cartonStore;
        this.shipmentStore = shipmentStore;
        this.shipmentRecordStore = shipmentRecordStore;
        this.shipmentDispatchStore = shipmentDispatchStore;
    }

    @Transactional
    public PackingView handle(CompletePackingCommand command) {
        Shipment shipment = packingService.requireShipment(command.shipmentId(), command.owners());
        PackingWork work = packingService.lockStartedWork(shipment);
        if (work.status() == PackingWorkStatus.COMPLETED) {
            return packingService.view(shipment);
        }
        packingService.requireNotStoppedByCancellation(shipment);
        work.complete(
                cartonStore.findByShipmentId(shipment.id()),
                packingService.requirementsOf(shipment),
                command.userId(),
                command.completedAt());
        packingWorkStore.save(work);
        shipment.recordPackingCompleted(command.completedAt());
        shipmentStore.save(shipment);
        shipmentRecordStore.save(ShipmentRecord.by(shipment.id(), ShipmentRecordType.PACKED, command.userId()));
        shipmentDispatchStore.save(ShipmentDispatch.pack(IdGenerator.nextId(), shipment.id(), command.completedAt()));
        return packingService.view(shipment);
    }
}
