package com.flowzati.archone.inbound.domain.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum InboundErrorCode implements ErrorCode {
    REQUEST_CONFLICT("INBOUND_REQUEST_CONFLICT"),
    ORDER_NOT_CANCELLABLE("INBOUND_ORDER_NOT_CANCELLABLE"),
    RECEIVING_CLOSED("INBOUND_RECEIVING_CLOSED"),
    RECEIVING_NOT_CLOSABLE("INBOUND_RECEIVING_NOT_CLOSABLE"),
    ARRIVAL_STATE_INVALID("INBOUND_ARRIVAL_STATE_INVALID"),
    SKU_NOT_IN_ORDER("INBOUND_SKU_NOT_IN_ORDER"),
    SKU_NOT_ACCEPTED("INBOUND_SKU_NOT_ACCEPTED"),
    REMAINING_DECISION_REQUIRED("INBOUND_REMAINING_DECISION_REQUIRED"),
    PUTAWAY_EXCEEDS_ACCEPTED("INBOUND_PUTAWAY_EXCEEDS_ACCEPTED"),
    ACCEPTED_BELOW_PUTAWAY("INBOUND_ACCEPTED_BELOW_PUTAWAY");

    private final String value;

    InboundErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
