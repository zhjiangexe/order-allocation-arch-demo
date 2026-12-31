package com.flowzati.archone.outbound.shipment.application.usecase;

import com.flowzati.archone.outbound.shipment.application.invocation.StageShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 出貨單的箱子都到門口了；重送不會多一筆紀錄。 */
@Service
public class StageShipmentUsecase {

    private static final Logger log = LoggerFactory.getLogger(StageShipmentUsecase.class);

    private final ShipmentStore shipmentStore;
    private final ShipmentRecordStore shipmentRecordStore;

    public StageShipmentUsecase(ShipmentStore shipmentStore, ShipmentRecordStore shipmentRecordStore) {
        this.shipmentStore = shipmentStore;
        this.shipmentRecordStore = shipmentRecordStore;
    }

    @Transactional
    public void handle(StageShipmentCommand command) {
        Shipment shipment = shipmentStore
                .findById(command.shipmentId())
                .orElseThrow(() -> new IllegalStateException("Shipment not found: " + command.shipmentId()));
        if (!shipment.stage(command.stagedAt())) {
            return;
        }
        shipmentStore.save(shipment);
        shipmentRecordStore.save(ShipmentRecord.by(shipment.id(), ShipmentRecordType.STAGED, command.stagedBy()));
        log.info("Outbound shipment staged: shipmentId={}", shipment.id());
    }
}
