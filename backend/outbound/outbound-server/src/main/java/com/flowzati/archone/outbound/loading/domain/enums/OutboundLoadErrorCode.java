package com.flowzati.archone.outbound.loading.domain.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum OutboundLoadErrorCode implements ErrorCode {
    /** 這座倉庫沒有這班車。 */
    NOT_FOUND("OUTBOUND_LOAD_NOT_FOUND"),
    /** 門口已停用，班車不能停。 */
    DOCK_DOOR_DISABLED("OUTBOUND_LOAD_DOCK_DOOR_DISABLED"),
    /** 已經停止加箱，不能再加單、換門口或上車。 */
    LOADING_CLOSED("OUTBOUND_LOAD_LOADING_CLOSED"),
    /** 還沒停止加箱，不能交接。 */
    LOADING_NOT_CLOSED("OUTBOUND_LOAD_LOADING_NOT_CLOSED"),
    /** 已經交接或取消，不能再改。 */
    FINISHED("OUTBOUND_LOAD_FINISHED"),
    /** 自己的車與貨主自取要記錄司機或取貨人。 */
    RECEIVER_REQUIRED("OUTBOUND_LOAD_RECEIVER_REQUIRED");

    private final String value;

    OutboundLoadErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
