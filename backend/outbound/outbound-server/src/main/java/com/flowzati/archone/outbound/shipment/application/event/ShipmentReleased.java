package com.flowzati.archone.outbound.shipment.application.event;

import java.time.Instant;
import java.util.UUID;

/** 出貨單已由一個波次放行到現場，等 Inventory 決定從哪些儲位拿貨。 */
public record ShipmentReleased(UUID shipmentId, UUID stockOperationId, UUID orderId, UUID waveId, Instant releasedAt) {

    public ShipmentReleased {
        if (shipmentId == null || stockOperationId == null || orderId == null || waveId == null || releasedAt == null) {
            throw new IllegalArgumentException("Released shipment requires IDs and release time");
        }
    }
}
