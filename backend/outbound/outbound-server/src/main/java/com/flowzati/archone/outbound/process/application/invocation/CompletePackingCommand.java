package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.time.Instant;
import java.util.UUID;

/**
 * 完成一張出貨單的包裝。
 *
 * @param userId 完成的人；系統或沒有登入功能的部署是 {@code null}
 */
public record CompletePackingCommand(UUID shipmentId, AccessibleOwners owners, UUID userId, Instant completedAt) {

    public CompletePackingCommand {
        if (shipmentId == null || owners == null || completedAt == null) {
            throw new IllegalArgumentException(
                    "Completing packing requires a shipment, the caller's owners and a time");
        }
    }
}
