package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.outbound.picking.domain.enums.PickingWorkStatus;
import com.flowzati.archone.outbound.process.application.invocation.RecordPickingProgressCommand;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 揀貨工作開始或完成時，同步更新出貨單的揀貨狀態。 */
@Service
public class RecordPickingProgressUsecase {

    private final ShipmentStore shipmentStore;
    private final ShipmentRecordStore shipmentRecordStore;

    public RecordPickingProgressUsecase(ShipmentStore shipmentStore, ShipmentRecordStore shipmentRecordStore) {
        this.shipmentStore = shipmentStore;
        this.shipmentRecordStore = shipmentRecordStore;
    }

    /** 必須在發布事件的那個交易裡執行：兩邊一起成功或一起 rollback，不會留下半套狀態。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public void execute(RecordPickingProgressCommand command) {
        Shipment shipment = shipmentStore
                .findById(command.shipmentId())
                .orElseThrow(() -> new IllegalStateException("Shipment not found: " + command.shipmentId()));
        if (command.status() == PickingWorkStatus.COMPLETED) {
            boolean alreadyPicked = shipment.status() == ShipmentStatus.PICKED;
            shipment.recordPickingCompleted(command.occurredAt());
            if (!alreadyPicked) {
                shipmentRecordStore.save(ShipmentRecord.by(shipment.id(), ShipmentRecordType.PICKED, command.userId()));
            }
        } else if (command.status() == PickingWorkStatus.IN_PROGRESS
                || command.status() == PickingWorkStatus.EXCEPTION) {
            boolean alreadyPicking = shipment.status() == ShipmentStatus.PICKING;
            shipment.recordPickingStarted(command.occurredAt());
            if (!alreadyPicking) {
                shipmentRecordStore.save(
                        ShipmentRecord.by(shipment.id(), ShipmentRecordType.PICKING_STARTED, command.userId()));
            }
        } else {
            return;
        }
        shipmentStore.save(shipment);
    }
}
