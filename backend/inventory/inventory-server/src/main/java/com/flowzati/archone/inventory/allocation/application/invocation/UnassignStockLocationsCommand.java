package com.flowzati.archone.inventory.allocation.application.invocation;

import java.util.UUID;

/** 出貨單已收回，請把已指定的儲位拿掉；數量仍然保留。 */
public record UnassignStockLocationsCommand(UUID stockOperationId) {

    public UnassignStockLocationsCommand {
        if (stockOperationId == null) {
            throw new IllegalArgumentException("Stock operation ID is required");
        }
    }
}
