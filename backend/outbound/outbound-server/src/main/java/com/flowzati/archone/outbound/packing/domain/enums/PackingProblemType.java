package com.flowzati.archone.outbound.packing.domain.enums;

/** 完成包裝前要解決的問題；每一種各自檢查，全部列出。 */
public enum PackingProblemType {
    /** 這個商品裝箱的數量不等於揀到的數量。 */
    QUANTITY_MISMATCH,
    /** 物流商要求每一箱都要有重量，這一箱沒有填。 */
    WEIGHT_MISSING,
    /** 物流商要求每一箱各自的物流單號，這個單號卻用在不只一箱。 */
    TRACKING_NO_SHARED
}
