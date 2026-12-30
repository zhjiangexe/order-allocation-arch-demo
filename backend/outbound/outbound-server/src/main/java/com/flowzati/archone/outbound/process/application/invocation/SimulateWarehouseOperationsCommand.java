package com.flowzati.archone.outbound.process.application.invocation;

import java.time.Instant;
import java.util.UUID;

/** 要求目前的模擬倉庫作業 將一張到期 Shipment 完整推進到 carrier handover。 */
public record SimulateWarehouseOperationsCommand(UUID shipmentId, Instant processedAt) {

    public SimulateWarehouseOperationsCommand {
        if (shipmentId == null || processedAt == null) {
            throw new IllegalArgumentException("Shipment simulation requires Shipment ID and processing time");
        }
    }
}
