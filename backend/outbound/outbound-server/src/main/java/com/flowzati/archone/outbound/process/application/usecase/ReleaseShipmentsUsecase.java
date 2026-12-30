package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.outbound.process.application.invocation.ReleaseShipmentsCommand;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentReleased;
import com.flowzati.archone.outbound.shipment.application.port.ShipmentReleasedPublisher;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 波次放行後，把其中每張未取消的出貨單標記為已放行；揀貨工作等 Inventory 決定儲位後才建立。 */
@Service
public class ReleaseShipmentsUsecase {

    private final ShipmentStore shipmentStore;
    private final ShipmentRecordStore shipmentRecordStore;
    private final ShipmentReleasedPublisher shipmentReleasedPublisher;

    public ReleaseShipmentsUsecase(
            ShipmentStore shipmentStore,
            ShipmentRecordStore shipmentRecordStore,
            ShipmentReleasedPublisher shipmentReleasedPublisher) {
        this.shipmentStore = shipmentStore;
        this.shipmentRecordStore = shipmentRecordStore;
        this.shipmentReleasedPublisher = shipmentReleasedPublisher;
    }

    /** 必須在發布事件的那個交易裡執行：兩邊一起成功或一起 rollback，不會留下半套狀態。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public void execute(ReleaseShipmentsCommand command) {
        for (UUID shipmentId : command.shipmentIds()) {
            Shipment shipment = shipmentStore
                    .findById(shipmentId)
                    .orElseThrow(() -> new IllegalStateException("Shipment not found: " + shipmentId));
            if (shipment.status() == ShipmentStatus.CANCELLED) {
                continue;
            }
            if (shipment.releaseToWave(command.waveId(), command.releasedAt())) {
                shipmentStore.save(shipment);
                shipmentRecordStore.save(ShipmentRecord.of(shipment.id(), ShipmentRecordType.RELEASED));
                shipmentReleasedPublisher.publish(new ShipmentReleased(
                        shipment.id(), shipment.stockOperationId(), shipment.orderId(), command.releasedAt()));
            }
        }
    }
}
