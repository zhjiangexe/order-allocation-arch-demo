package com.flowzati.archone.inventory.movement.application.invocation;

/**
 * 把現有數量改成實際點到的數量。
 *
 * @param expectedOnHandQuantity 操作的人當時看到的數量；已經被別的動作改變時不更正，避免蓋掉剛發生的收貨或出貨
 */
public record CorrectStockQuantityCommand(
        StockCorrectionDetails details, int expectedOnHandQuantity, int actualOnHandQuantity) {

    public CorrectStockQuantityCommand {
        if (details == null) {
            throw new IllegalArgumentException("Correction details are required");
        }
        if (actualOnHandQuantity < 0) {
            throw new IllegalArgumentException("Actual on-hand quantity cannot be negative");
        }
        if (actualOnHandQuantity == expectedOnHandQuantity) {
            throw new IllegalArgumentException("The corrected quantity must be different");
        }
    }
}
