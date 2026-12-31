package com.flowzati.archone.outbound.loading.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum OutboundLoadErrorCode implements ErrorCode {
    /** 這座倉庫沒有這班車。 */
    NOT_FOUND("OUTBOUND_LOAD_NOT_FOUND"),
    /** 門口已停用，班車不能停。 */
    DOCK_DOOR_DISABLED("OUTBOUND_LOAD_DOCK_DOOR_DISABLED");

    private final String value;

    OutboundLoadErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
