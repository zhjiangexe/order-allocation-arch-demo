package com.flowzati.archone.inventory.movement.application.invocation;

import java.util.UUID;

/** 貨其實放在另一個儲位；可以只更正一部分數量。 */
public record CorrectStockLocationCommand(StockCorrectionDetails details, int quantity, UUID actualLocationId) {

    public CorrectStockLocationCommand {
        if (details == null || actualLocationId == null) {
            throw new IllegalArgumentException("Correction details and the actual location are required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity to correct must be positive");
        }
    }
}
