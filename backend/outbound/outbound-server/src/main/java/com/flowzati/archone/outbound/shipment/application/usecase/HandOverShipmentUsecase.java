package com.flowzati.archone.outbound.shipment.application.usecase;

import com.flowzati.archone.outbound.shipment.application.event.ShipmentHandedOver;
import com.flowzati.archone.outbound.shipment.application.invocation.HandOverShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.port.ShipmentHandedOverPublisher;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 出貨單交給物流商，之後扣庫存、訂單履約完成；重送不會再發布一次。離開倉庫後的運送不歸這裡管。 */
@Service
public class HandOverShipmentUsecase {

    private static final Logger log = LoggerFactory.getLogger(HandOverShipmentUsecase.class);

    private final ShipmentStore shipmentStore;
    private final ShipmentRecordStore shipmentRecordStore;
    private final ShipmentHandedOverPublisher shipmentHandedOverPublisher;

    public HandOverShipmentUsecase(
            ShipmentStore shipmentStore,
            ShipmentRecordStore shipmentRecordStore,
            ShipmentHandedOverPublisher shipmentHandedOverPublisher) {
        this.shipmentStore = shipmentStore;
        this.shipmentRecordStore = shipmentRecordStore;
        this.shipmentHandedOverPublisher = shipmentHandedOverPublisher;
    }

    @Transactional
    public void handle(HandOverShipmentCommand command) {
        Shipment shipment = shipmentStore
                .findById(command.shipmentId())
                .orElseThrow(() -> new IllegalStateException("Shipment not found: " + command.shipmentId()));
        if (!shipment.handOverToCarrier(command.handedOverAt())) {
            return;
        }
        shipmentStore.save(shipment);
        shipmentRecordStore.save(
                ShipmentRecord.by(shipment.id(), ShipmentRecordType.HANDED_OVER, command.handedOverBy()));
        shipmentHandedOverPublisher.publish(ShipmentHandedOver.from(shipment, command.handedOverAt()));
        log.info("Outbound shipment handed over: shipmentId={}", shipment.id());
    }
}
