package com.flowzati.archone.outbound.shipment.domain.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum ShipmentErrorCode implements ErrorCode {
    CANCELLATION_REQUEST_CONFLICT("OUTBOUND_SHIPMENT_CANCELLATION_REQUEST_CONFLICT"),
    NOT_AWAITING_PICKING("OUTBOUND_SHIPMENT_NOT_AWAITING_PICKING");

    private final String value;

    ShipmentErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
