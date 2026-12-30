package com.flowzati.archone.outbound.shipment.application.invocation;

import java.util.UUID;

/** 這張單保留的貨已不夠，停止派工並等待補貨。 */
public record HoldShipmentForStockCommand(UUID stockOperationId) {

    public HoldShipmentForStockCommand {
        if (stockOperationId == null) {
            throw new IllegalArgumentException("Stock operation ID is required");
        }
    }
}
