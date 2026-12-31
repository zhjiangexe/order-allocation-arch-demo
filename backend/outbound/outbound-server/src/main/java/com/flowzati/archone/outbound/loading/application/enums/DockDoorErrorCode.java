package com.flowzati.archone.outbound.loading.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum DockDoorErrorCode implements ErrorCode {
    /** 這座倉庫沒有這個門口。 */
    NOT_FOUND("OUTBOUND_DOCK_DOOR_NOT_FOUND"),
    /** 同一座倉庫已經有這個代碼的門口。 */
    CODE_EXISTS("OUTBOUND_DOCK_DOOR_CODE_EXISTS");

    private final String value;

    DockDoorErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
