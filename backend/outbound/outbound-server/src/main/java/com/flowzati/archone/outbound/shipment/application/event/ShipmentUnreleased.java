package com.flowzati.archone.outbound.shipment.application.event;

import java.time.Instant;
import java.util.UUID;

/**
 * 還沒開始揀的出貨單已收回；Inventory 要把已指定的儲位拿掉，數量仍然保留。
 *
 * @param waveId 收回前由哪一個波次放行
 */
public record ShipmentUnreleased(
        UUID shipmentId, UUID stockOperationId, UUID orderId, UUID waveId, Instant unreleasedAt) {

    public ShipmentUnreleased {
        if (shipmentId == null
                || stockOperationId == null
                || orderId == null
                || waveId == null
                || unreleasedAt == null) {
            throw new IllegalArgumentException("Unreleased shipment requires IDs and unrelease time");
        }
    }
}
