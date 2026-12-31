package com.flowzati.archone.outbound.packing.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum PackingApplicationErrorCode implements ErrorCode {
    /** 同一家物流商的這個物流單號已經用在另一張出貨單。 */
    TRACKING_NO_USED_BY_ANOTHER_SHIPMENT("OUTBOUND_PACKING_TRACKING_NO_USED_BY_ANOTHER_SHIPMENT");

    private final String value;

    PackingApplicationErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
