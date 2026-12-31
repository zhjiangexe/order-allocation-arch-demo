package com.flowzati.archone.outbound.picking.application.event;

import com.flowzati.archone.outbound.picking.domain.enums.PickingWorkStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * PickingWork 的作業狀態已改變；Shipment 只投影這個 checkpoint，不持有 PickTask。
 *
 * @param changedBy 造成這次改變的人；系統或沒有登入功能的部署為 {@code null}
 */
public record PickingWorkStatusChanged(
        UUID pickingWorkId, UUID shipmentId, PickingWorkStatus status, Instant occurredAt, UUID changedBy) {

    public PickingWorkStatusChanged {
        if (pickingWorkId == null || shipmentId == null || status == null || occurredAt == null) {
            throw new IllegalArgumentException("PickingWorkStatusChanged requires identities, status and time");
        }
    }
}
