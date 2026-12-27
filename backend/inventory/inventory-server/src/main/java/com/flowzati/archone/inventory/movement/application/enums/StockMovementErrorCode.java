package com.flowzati.archone.inventory.movement.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum StockMovementErrorCode implements ErrorCode {
    ALLOCATION_SET_STALE("INVENTORY_ALLOCATION_SET_STALE"),
    STOCK_RECEIPT_REQUEST_CONFLICT("INVENTORY_STOCK_RECEIPT_REQUEST_CONFLICT"),
    SOURCE_MOVEMENT_CONFLICT("INVENTORY_SOURCE_MOVEMENT_CONFLICT"),
    STOCK_QUANT_NOT_FOUND("INVENTORY_STOCK_QUANT_NOT_FOUND"),
    STOCK_LOCATION_NOT_FOUND("INVENTORY_STOCK_LOCATION_NOT_FOUND"),
    STOCK_LOCATION_IN_ANOTHER_FACILITY("INVENTORY_STOCK_LOCATION_IN_ANOTHER_FACILITY"),
    /** 要更正的數量裡有已保留給訂單的。 */
    STOCK_RESERVED("INVENTORY_STOCK_RESERVED"),
    /** 現有數量和操作的人看到的不同。 */
    STOCK_CHANGED("INVENTORY_STOCK_CHANGED"),
    STOCK_CORRECTION_CONFLICT("INVENTORY_STOCK_CORRECTION_CONFLICT");

    private final String value;

    StockMovementErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
