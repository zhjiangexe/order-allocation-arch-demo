package com.flowzati.archone.orchestration.contract.activity.inventory;

import java.util.Objects;
import java.util.UUID;

/** 出貨單已收回，請 Inventory 把已指定的儲位拿掉；數量仍然保留。 */
public record UnassignStockLocationsActivityInput(String processId, UUID stockOperationId) {

    public UnassignStockLocationsActivityInput {
        if (processId == null || processId.isBlank()) {
            throw new IllegalArgumentException("Process ID is required");
        }
        Objects.requireNonNull(stockOperationId, "Stock operation ID is required");
    }
}
