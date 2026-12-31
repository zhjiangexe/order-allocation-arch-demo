package com.flowzati.archone.outbound.picking.domain.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum PickingErrorCode implements ErrorCode {
    /** 還沒有人按開始。 */
    NOT_STARTED("OUTBOUND_PICKING_NOT_STARTED"),
    /** 已經揀完或已取消。 */
    CLOSED("OUTBOUND_PICKING_CLOSED"),
    /** 這張工作現在在別人手上。 */
    HELD_BY_ANOTHER_PICKER("OUTBOUND_PICKING_HELD_BY_ANOTHER_PICKER"),
    /** 沒有掃儲位或商品，也沒有說明為什麼掃不了。 */
    SCAN_REQUIRED("OUTBOUND_PICKING_SCAN_REQUIRED"),
    WRONG_LOCATION("OUTBOUND_PICKING_WRONG_LOCATION"),
    WRONG_SKU("OUTBOUND_PICKING_WRONG_SKU"),
    /** 這個儲位同一個商品有好幾種效期，沒有確認拿的是要求的那一種。 */
    EXPIRY_NOT_CONFIRMED("OUTBOUND_PICKING_EXPIRY_NOT_CONFIRMED");

    private final String value;

    PickingErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
