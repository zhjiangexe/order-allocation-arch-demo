package com.flowzati.archone.outbound.shipment.domain.valueobject;

import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import java.util.UUID;

/**
 * 出貨單上發生過的一件事，只新增、不修改。
 *
 * @param cancellationRequestId 由哪一次取消申請造成；與取消無關時為 {@code null}
 */
public record ShipmentRecord(UUID shipmentId, ShipmentRecordType type, UUID cancellationRequestId) {

    public ShipmentRecord {
        if (shipmentId == null || type == null) {
            throw new IllegalArgumentException("Shipment record requires a shipment and a type");
        }
    }

    public static ShipmentRecord of(UUID shipmentId, ShipmentRecordType type) {
        return new ShipmentRecord(shipmentId, type, null);
    }
}
