package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.outbound.dispatch.domain.enums.ShipmentDispatchStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * 一張出貨單的出庫作業（包裝、集貨、交給物流）狀態改變了。
 *
 * @param changedBy 操作的人；系統做的為 {@code null}
 */
public record RecordDispatchProgressCommand(
        UUID shipmentId, ShipmentDispatchStatus status, Instant occurredAt, UUID changedBy) {

    public RecordDispatchProgressCommand {
        if (shipmentId == null || status == null || occurredAt == null) {
            throw new IllegalArgumentException("Shipment, dispatch status and time are required");
        }
    }
}
