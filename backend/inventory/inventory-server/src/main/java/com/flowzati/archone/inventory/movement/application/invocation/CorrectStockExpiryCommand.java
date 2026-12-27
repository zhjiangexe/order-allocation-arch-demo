package com.flowzati.archone.inventory.movement.application.invocation;

import java.time.LocalDate;

/** 效期記錯了；可以只更正一部分數量。 */
public record CorrectStockExpiryCommand(StockCorrectionDetails details, int quantity, LocalDate actualExpiryDate) {

    public CorrectStockExpiryCommand {
        if (details == null || actualExpiryDate == null) {
            throw new IllegalArgumentException("Correction details and the actual expiry date are required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity to correct must be positive");
        }
    }
}
