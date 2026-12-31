package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.time.Instant;
import java.util.UUID;

/**
 * 收回一張已放行、還沒開始揀的出貨單。
 *
 * @param userId 操作的人；沒有登入功能的部署是 {@code null}
 */
public record UnreleaseShipmentCommand(
        UUID shipmentId, AccessibleOwners owners, UUID userId, String reason, Instant unreleasedAt) {

    public UnreleaseShipmentCommand {
        if (shipmentId == null || owners == null || unreleasedAt == null) {
            throw new IllegalArgumentException("Unrelease requires a shipment, the caller's owners and a time");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required to unrelease a shipment");
        }
    }
}
