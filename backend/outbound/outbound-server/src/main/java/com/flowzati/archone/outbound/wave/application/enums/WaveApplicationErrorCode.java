package com.flowzati.archone.outbound.wave.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum WaveApplicationErrorCode implements ErrorCode {
    NO_RELEASABLE_SHIPMENT("OUTBOUND_WAVE_NO_RELEASABLE_SHIPMENT");

    private final String value;

    WaveApplicationErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
