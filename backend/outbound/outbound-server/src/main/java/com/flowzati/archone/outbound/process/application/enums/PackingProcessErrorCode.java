package com.flowzati.archone.outbound.process.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum PackingProcessErrorCode implements ErrorCode {
    CARTON_NOT_FOUND("OUTBOUND_PACKING_CARTON_NOT_FOUND"),
    /** 這張出貨單還沒揀完，或已經過了包裝這一步。 */
    NOT_AWAITING_PACKING("OUTBOUND_PACKING_NOT_AWAITING_PACKING"),
    /** 還沒有人按開始包裝。 */
    NOT_STARTED("OUTBOUND_PACKING_NOT_STARTED"),
    /** 這張出貨單已申請取消或已取消，不能再包。 */
    STOPPED_BY_CANCELLATION("OUTBOUND_PACKING_STOPPED_BY_CANCELLATION");

    private final String value;

    PackingProcessErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
