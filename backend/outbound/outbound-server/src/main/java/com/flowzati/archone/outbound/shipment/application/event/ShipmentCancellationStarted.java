package com.flowzati.archone.outbound.shipment.application.event;

import java.time.Instant;
import java.util.UUID;

/** 已經開始揀的出貨單申請取消；現場要停下，拿走的貨要找回來。 */
public record ShipmentCancellationStarted(UUID shipmentId, UUID cancellationRequestId, Instant startedAt) {

    public ShipmentCancellationStarted {
        if (shipmentId == null || cancellationRequestId == null || startedAt == null) {
            throw new IllegalArgumentException("Shipment, cancellation request and time are required");
        }
    }
}
