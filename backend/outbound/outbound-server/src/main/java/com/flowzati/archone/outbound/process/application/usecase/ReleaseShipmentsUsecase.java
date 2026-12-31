package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.outbound.process.application.invocation.ReleaseShipmentsCommand;
import com.flowzati.archone.outbound.settings.application.store.OutboundSettingsStore;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentReleased;
import com.flowzati.archone.outbound.shipment.application.port.ShipmentReleasedPublisher;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 波次放行後，把其中每張出貨單標記為已放行；揀貨工作等 Inventory 決定儲位後才建立。 */
@Service
public class ReleaseShipmentsUsecase {

    private final ShipmentStore shipmentStore;
    private final OutboundSettingsStore outboundSettingsStore;
    private final ShipmentRecordStore shipmentRecordStore;
    private final ShipmentReleasedPublisher shipmentReleasedPublisher;

    public ReleaseShipmentsUsecase(
            ShipmentStore shipmentStore,
            OutboundSettingsStore outboundSettingsStore,
            ShipmentRecordStore shipmentRecordStore,
            ShipmentReleasedPublisher shipmentReleasedPublisher) {
        this.shipmentStore = shipmentStore;
        this.outboundSettingsStore = outboundSettingsStore;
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
            boolean stagingRequired =
                    outboundSettingsStore.findByFacility(shipment.facilityId()).stagingRequired();
            if (shipment.release(command.waveId(), stagingRequired, command.releasedAt())) {
                shipmentStore.save(shipment);
                shipmentRecordStore.save(
                        ShipmentRecord.by(shipment.id(), ShipmentRecordType.RELEASED, command.releasedBy()));
                shipmentReleasedPublisher.publish(new ShipmentReleased(
                        shipment.id(),
                        shipment.stockOperationId(),
                        shipment.orderId(),
                        command.waveId(),
                        command.releasedAt()));
            }
        }
    }
}
