package com.flowzati.archone.outbound.process.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum PutbackProcessErrorCode implements ErrorCode {
    PUTBACK_WORK_NOT_FOUND("OUTBOUND_PUTBACK_WORK_NOT_FOUND"),
    /** 掃到的儲位不屬於這座倉庫。 */
    LOCATION_NOT_IN_FACILITY("OUTBOUND_PUTBACK_LOCATION_NOT_IN_FACILITY"),
    /** 同一個編號已經用在不同內容的紀錄上。 */
    REQUEST_CONFLICT("OUTBOUND_PUTBACK_REQUEST_CONFLICT");

    private final String value;

    PutbackProcessErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
