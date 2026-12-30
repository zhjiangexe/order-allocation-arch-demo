package com.flowzati.archone.orchestration.contract.activity.inventory;

import java.util.Objects;
import java.util.UUID;

/** 出貨單已放行，請 Inventory 決定從哪些儲位拿貨。 */
public record AssignStockLocationsActivityInput(String processId, UUID stockOperationId) {

    public AssignStockLocationsActivityInput {
        if (processId == null || processId.isBlank()) {
            throw new IllegalArgumentException("Process ID is required");
        }
        Objects.requireNonNull(stockOperationId, "Stock operation ID is required");
    }
}
