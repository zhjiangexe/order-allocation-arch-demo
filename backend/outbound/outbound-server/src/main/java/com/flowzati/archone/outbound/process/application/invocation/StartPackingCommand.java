package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.time.Instant;
import java.util.UUID;

/**
 * 開始包裝一張已經揀完的出貨單。
 *
 * @param userId 開始的人；系統或沒有登入功能的部署是 {@code null}
 */
public record StartPackingCommand(UUID shipmentId, AccessibleOwners owners, UUID userId, Instant startedAt) {

    public StartPackingCommand {
        if (shipmentId == null || owners == null || startedAt == null) {
            throw new IllegalArgumentException("Starting to pack requires a shipment, the caller's owners and a time");
        }
    }
}
