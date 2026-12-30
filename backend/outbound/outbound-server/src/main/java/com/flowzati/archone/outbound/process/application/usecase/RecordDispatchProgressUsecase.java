package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.outbound.dispatch.application.event.ShipmentHandedOver;
import com.flowzati.archone.outbound.dispatch.application.port.ShipmentHandedOverPublisher;
import com.flowzati.archone.outbound.dispatch.domain.enums.ShipmentDispatchStatus;
import com.flowzati.archone.outbound.process.application.invocation.RecordDispatchProgressCommand;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 出庫作業包裝、暫存、交給物流時，同步更新出貨單；交給物流時對外發布「已交接」。 */
@Service
public class RecordDispatchProgressUsecase {

    private final ShipmentStore shipmentStore;
    private final ShipmentRecordStore shipmentRecordStore;
    private final ShipmentHandedOverPublisher shipmentHandedOverPublisher;

    public RecordDispatchProgressUsecase(
            ShipmentStore shipmentStore,
            ShipmentRecordStore shipmentRecordStore,
            ShipmentHandedOverPublisher shipmentHandedOverPublisher) {
        this.shipmentStore = shipmentStore;
        this.shipmentRecordStore = shipmentRecordStore;
        this.shipmentHandedOverPublisher = shipmentHandedOverPublisher;
    }

    /** 必須在發布事件的那個交易裡執行：兩邊一起成功或一起 rollback，不會留下半套狀態。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public void execute(RecordDispatchProgressCommand command) {
        Shipment shipment = shipmentStore
                .findById(command.shipmentId())
                .orElseThrow(() -> new IllegalStateException("Shipment not found: " + command.shipmentId()));
        ShipmentStatus statusBefore = shipment.status();
        boolean publishHandover = false;
        ShipmentRecordType recordType;
        if (command.status() == ShipmentDispatchStatus.PACKED) {
            shipment.pack(command.occurredAt());
            recordType = ShipmentRecordType.PACKED;
        } else if (command.status() == ShipmentDispatchStatus.STAGED) {
            shipment.stage(command.occurredAt());
            recordType = ShipmentRecordType.STAGED;
        } else if (command.status() == ShipmentDispatchStatus.HANDED_OVER) {
            if (!shipment.handOverToCarrier(command.occurredAt())) {
                return;
            }
            publishHandover = true;
            recordType = ShipmentRecordType.HANDED_OVER;
        } else {
            return;
        }
        shipmentStore.save(shipment);
        // 重送的進度不會改變狀態，也就不會多一筆紀錄。
        if (shipment.status() != statusBefore) {
            shipmentRecordStore.save(ShipmentRecord.of(shipment.id(), recordType));
        }
        if (publishHandover) {
            shipmentHandedOverPublisher.publish(ShipmentHandedOver.from(shipment, command.occurredAt()));
        }
    }
}
