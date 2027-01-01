package com.flowzati.archone.inventory.movement.application.invocation;

import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationSource;

/** 來源訂單已取消。 */
public record CancelSourceStockMovementsCommand(StockOperationSource source) {

    public CancelSourceStockMovementsCommand {
        if (source == null) {
            throw new IllegalArgumentException("Movement source is required");
        }
    }
}
