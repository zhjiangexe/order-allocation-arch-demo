package com.flowzati.archone.outbound.process.application.invocation;

import java.time.Instant;
import java.util.UUID;

/** 要求模擬作業把一張已有揀貨工作的出貨單做到交給物流商。 */
public record SimulatePickingToHandoverCommand(UUID shipmentId, Instant processedAt) {

    public SimulatePickingToHandoverCommand {
        if (shipmentId == null || processedAt == null) {
            throw new IllegalArgumentException("Shipment simulation requires Shipment ID and processing time");
        }
    }
}
