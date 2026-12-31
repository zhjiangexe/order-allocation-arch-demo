package com.flowzati.archone.outbound.shipment.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.time.Instant;
import java.util.UUID;

/**
 * 把一張還沒開始揀的出貨單調到佇列最前面。
 *
 * @param userId 操作的人；沒有登入功能的部署是 {@code null}
 */
public record ExpediteShipmentCommand(
        UUID shipmentId, AccessibleOwners owners, UUID userId, String reason, Instant expeditedAt) {

    public ExpediteShipmentCommand {
        if (shipmentId == null || owners == null || expeditedAt == null) {
            throw new IllegalArgumentException("Expedite requires a shipment, the caller's owners and a time");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required to expedite a shipment");
        }
    }
}
