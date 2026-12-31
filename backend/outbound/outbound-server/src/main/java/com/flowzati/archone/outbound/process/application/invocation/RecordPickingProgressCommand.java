package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.outbound.picking.domain.enums.PickingWorkStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * 一張出貨單的揀貨工作狀態改變了。
 *
 * @param userId 造成這次改變的人；系統或沒有登入功能的部署為 {@code null}
 */
public record RecordPickingProgressCommand(UUID shipmentId, PickingWorkStatus status, Instant occurredAt, UUID userId) {

    public RecordPickingProgressCommand {
        if (shipmentId == null || status == null || occurredAt == null) {
            throw new IllegalArgumentException("Shipment, picking status and time are required");
        }
    }
}
