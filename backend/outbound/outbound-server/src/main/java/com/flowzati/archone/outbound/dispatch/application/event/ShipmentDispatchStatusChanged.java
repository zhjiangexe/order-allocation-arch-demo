package com.flowzati.archone.outbound.dispatch.application.event;

import com.flowzati.archone.outbound.dispatch.domain.enums.ShipmentDispatchStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * ShipmentDispatch checkpoint 已完成；Shipment 只保存跨流程可見的 lifecycle projection。
 *
 * @param changedBy 操作的人；系統做的為 {@code null}
 */
public record ShipmentDispatchStatusChanged(
        UUID shipmentDispatchId, UUID shipmentId, ShipmentDispatchStatus status, Instant occurredAt, UUID changedBy) {

    public ShipmentDispatchStatusChanged {
        if (shipmentDispatchId == null || shipmentId == null || status == null || occurredAt == null) {
            throw new IllegalArgumentException("ShipmentDispatchStatusChanged requires identities, status and time");
        }
    }
}
