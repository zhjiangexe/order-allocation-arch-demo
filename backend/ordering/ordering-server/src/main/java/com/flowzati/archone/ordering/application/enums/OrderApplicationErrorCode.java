package com.flowzati.archone.ordering.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum OrderApplicationErrorCode implements ErrorCode {
    ORDER_NOT_FOUND("ORDER_NOT_FOUND"),
    /** 訂單指定的物流商不存在，或已經停用。 */
    CARRIER_NOT_AVAILABLE("ORDER_CARRIER_NOT_AVAILABLE"),
    /** 沒有效期的商品，不能指定出貨時至少剩幾天。 */
    PRODUCT_HAS_NO_EXPIRY_DATE("ORDER_PRODUCT_HAS_NO_EXPIRY_DATE");

    private final String value;

    OrderApplicationErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
