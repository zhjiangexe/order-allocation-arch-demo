package com.flowzati.archone.outbound.packing.domain.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum PackingErrorCode implements ErrorCode {
    /** 已經完成包裝或已取消，不能再改。 */
    CLOSED("OUTBOUND_PACKING_CLOSED"),
    /** 這張出貨單沒有揀到這個商品。 */
    SKU_NOT_PICKED("OUTBOUND_PACKING_SKU_NOT_PICKED"),
    /** 這次要裝的數量加上已經裝的，超過揀到的數量。 */
    QUANTITY_EXCEEDS_PICKED("OUTBOUND_PACKING_QUANTITY_EXCEEDS_PICKED"),
    /** 自己的車與貨主自取沒有物流單號。 */
    TRACKING_NO_NOT_APPLICABLE("OUTBOUND_PACKING_TRACKING_NO_NOT_APPLICABLE"),
    /** 這家物流商要求每一箱各自的物流單號。 */
    TRACKING_NO_NOT_SHAREABLE("OUTBOUND_PACKING_TRACKING_NO_NOT_SHAREABLE"),
    /** 還有問題沒解決，不能完成包裝。 */
    HAS_PROBLEMS("OUTBOUND_PACKING_HAS_PROBLEMS"),
    /** 這個箱子已經移除或已取消。 */
    CARTON_NOT_PACKED("OUTBOUND_PACKING_CARTON_NOT_PACKED");

    private final String value;

    PackingErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
