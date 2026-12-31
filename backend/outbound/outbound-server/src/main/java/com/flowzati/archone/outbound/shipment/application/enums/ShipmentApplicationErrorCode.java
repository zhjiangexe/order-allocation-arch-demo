package com.flowzati.archone.outbound.shipment.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum ShipmentApplicationErrorCode implements ErrorCode {
    STOCK_OPERATION_SNAPSHOT_CONFLICT("OUTBOUND_SHIPMENT_STOCK_OPERATION_SNAPSHOT_CONFLICT"),
    SHIPMENT_NOT_FOUND("OUTBOUND_SHIPMENT_NOT_FOUND");

    private final String value;

    ShipmentApplicationErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
