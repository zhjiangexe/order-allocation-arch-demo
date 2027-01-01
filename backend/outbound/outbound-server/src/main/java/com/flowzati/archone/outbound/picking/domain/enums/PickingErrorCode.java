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
    EXPIRY_NOT_CONFIRMED("OUTBOUND_PICKING_EXPIRY_NOT_CONFIRMED"),
    /** 拿到的比要拿的少，沒有說是找不到還是壞了。 */
    SHORTAGE_REASON_REQUIRED("OUTBOUND_PICKING_SHORTAGE_REASON_REQUIRED"),
    /** 數量足夠，卻回報缺貨。 */
    NOTHING_SHORT("OUTBOUND_PICKING_NOTHING_SHORT"),
    /** 缺貨停下來了，不在任何人手上；補到貨後重新領取才能揀。 */
    PAUSED("OUTBOUND_PICKING_PAUSED"),
    /** 還有別的貨可以揀，不能先停下來。 */
    PICKS_REMAINING("OUTBOUND_PICKING_PICKS_REMAINING"),
    /** 缺貨停下來時，沒有說已揀的貨放在哪裡。 */
    HOLDING_PLACE_REQUIRED("OUTBOUND_PICKING_HOLDING_PLACE_REQUIRED");

    private final String value;

    PickingErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
