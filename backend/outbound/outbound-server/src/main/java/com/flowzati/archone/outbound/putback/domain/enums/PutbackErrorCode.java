package com.flowzati.archone.outbound.putback.domain.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum PutbackErrorCode implements ErrorCode {
    /** 已經有人回報找到貨，而且數量不同。 */
    ALREADY_FOUND("OUTBOUND_PUTBACK_ALREADY_FOUND"),
    /** 要先回報找到貨，才能放回儲位。 */
    GOODS_NOT_FOUND_YET("OUTBOUND_PUTBACK_GOODS_NOT_FOUND_YET"),
    /** 找到的比揀走的少時要寫原因。 */
    REASON_REQUIRED("OUTBOUND_PUTBACK_REASON_REQUIRED"),
    /** 沒有掃描商品，也沒有寫掃不了的原因。 */
    SCAN_REQUIRED("OUTBOUND_PUTBACK_SCAN_REQUIRED"),
    WRONG_SKU("OUTBOUND_PUTBACK_WRONG_SKU"),
    /** 超過還沒放回的數量。 */
    QUANTITY_EXCEEDED("OUTBOUND_PUTBACK_QUANTITY_EXCEEDED");

    private final String value;

    PutbackErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
