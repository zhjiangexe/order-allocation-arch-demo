package com.flowzati.archone.foundation.access;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum AccessErrorCode implements ErrorCode {
    OWNER_ACCESS_DENIED("OWNER_ACCESS_DENIED");

    private final String value;

    AccessErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
