package com.flowzati.archone.inventory.location.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum StockLocationErrorCode implements ErrorCode {
    STOCK_LOCATION_NOT_FOUND("INVENTORY_STOCK_LOCATION_NOT_FOUND"),
    /** 同一座倉庫已經有相同代碼的儲位。 */
    STOCK_LOCATION_CODE_EXISTS("INVENTORY_STOCK_LOCATION_CODE_EXISTS"),
    FACILITY_NOT_FOUND("INVENTORY_FACILITY_NOT_FOUND");

    private final String value;

    StockLocationErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
