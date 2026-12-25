package com.flowzati.archone.inventory.movement.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum StockMovementErrorCode implements ErrorCode {
    ALLOCATION_SET_STALE("INVENTORY_ALLOCATION_SET_STALE"),
    STOCK_RECEIPT_REQUEST_CONFLICT("INVENTORY_STOCK_RECEIPT_REQUEST_CONFLICT"),
    SOURCE_MOVEMENT_CONFLICT("INVENTORY_SOURCE_MOVEMENT_CONFLICT");

    private final String value;

    StockMovementErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
