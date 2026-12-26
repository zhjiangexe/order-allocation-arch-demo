package com.flowzati.archone.inbound.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum InboundApplicationErrorCode implements ErrorCode {
    ORDER_NOT_FOUND("INBOUND_ORDER_NOT_FOUND"),
    ARRIVAL_NOT_FOUND("INBOUND_ARRIVAL_NOT_FOUND"),
    PUTAWAY_NOT_FOUND("INBOUND_PUTAWAY_NOT_FOUND"),
    EXTERNAL_ORDER_NO_EXISTS("INBOUND_EXTERNAL_ORDER_NO_EXISTS");

    private final String value;

    InboundApplicationErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
