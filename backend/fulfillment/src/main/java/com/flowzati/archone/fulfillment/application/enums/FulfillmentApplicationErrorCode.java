package com.flowzati.archone.fulfillment.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum FulfillmentApplicationErrorCode implements ErrorCode {
    /** 與 Ordering 查無訂單的代碼相同，呼叫端分不出訂單不存在或沒有權限。 */
    ORDER_NOT_FOUND("ORDER_NOT_FOUND");

    private final String value;

    FulfillmentApplicationErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
