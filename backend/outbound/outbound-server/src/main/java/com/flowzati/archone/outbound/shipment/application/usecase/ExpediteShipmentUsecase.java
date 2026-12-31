package com.flowzati.archone.outbound.shipment.application.usecase;

import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.shipment.application.enums.ShipmentApplicationErrorCode;
import com.flowzati.archone.outbound.shipment.application.invocation.ExpediteShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 急單調到佇列最前面，並記下是誰、為什麼；不影響已經開始揀的單。 */
@Service
public class ExpediteShipmentUsecase {

    private final ShipmentStore shipmentStore;
    private final ShipmentRecordStore shipmentRecordStore;

    public ExpediteShipmentUsecase(ShipmentStore shipmentStore, ShipmentRecordStore shipmentRecordStore) {
        this.shipmentStore = shipmentStore;
        this.shipmentRecordStore = shipmentRecordStore;
    }

    /** @return 是否由這次呼叫調整；已經調過時為 {@code false}，不會多一筆紀錄 */
    @Transactional
    public boolean execute(ExpediteShipmentCommand command) {
        Shipment shipment = shipmentStore
                .findById(command.shipmentId())
                .orElseThrow(() -> new NotFoundException(
                        ShipmentApplicationErrorCode.SHIPMENT_NOT_FOUND,
                        "Shipment not found: " + command.shipmentId()));
        command.owners().requireAccess(shipment.ownerId());
        if (!shipment.expedite(command.expeditedAt())) {
            return false;
        }
        shipmentStore.save(shipment);
        shipmentRecordStore.save(ShipmentRecord.withReason(
                shipment.id(), ShipmentRecordType.EXPEDITED, command.userId(), command.reason()));
        return true;
    }
}
