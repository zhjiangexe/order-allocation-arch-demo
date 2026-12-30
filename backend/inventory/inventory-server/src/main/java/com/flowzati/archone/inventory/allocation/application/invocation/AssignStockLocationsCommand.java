package com.flowzati.archone.inventory.allocation.application.invocation;

import java.util.UUID;

/** 出貨單已放行，請決定從哪些儲位拿貨。 */
public record AssignStockLocationsCommand(UUID stockOperationId) {

    public AssignStockLocationsCommand {
        if (stockOperationId == null) {
            throw new IllegalArgumentException("Stock operation ID is required");
        }
    }
}
