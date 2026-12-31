package com.flowzati.archone.outbound.process.application.invocation;

import java.time.Instant;
import java.util.UUID;

/** 要求模擬作業放行一張到期的出貨單。 */
public record SimulateWaveReleaseCommand(UUID shipmentId, Instant processedAt) {

    public SimulateWaveReleaseCommand {
        if (shipmentId == null || processedAt == null) {
            throw new IllegalArgumentException("Wave release simulation requires Shipment ID and processing time");
        }
    }
}
