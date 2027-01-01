package com.flowzati.archone.outbound.process.application.invocation;

import java.time.Instant;
import java.util.UUID;

/** 要求模擬作業把一張取消中的出貨單已經拿走的貨找到並放回原儲位。 */
public record SimulatePutbackCommand(UUID shipmentId, Instant processedAt) {

    public SimulatePutbackCommand {
        if (shipmentId == null || processedAt == null) {
            throw new IllegalArgumentException("Putback simulation requires Shipment ID and processing time");
        }
    }
}
