package com.flowzati.archone.outbound.process.application.enums;

/** 一張單不能上車或交接的原因；每一種各自檢查，全部列出，任何人都不能關閉。不夠新鮮的貨由貨主同意照出後才不再列出。 */
public enum LoadingProblemType {
    /** 訂單已申請取消或已取消。 */
    CANCELLED,
    /** 還沒包裝完成。 */
    NOT_PACKED,
    /** 這個商品裝箱的數量不等於揀到的數量。 */
    QUANTITY_MISMATCH,
    /** 揀到的這個商品已經過期。 */
    EXPIRED,
    /** 揀到的這個商品離到期太近，貨主還沒同意照出。 */
    SHORT_DATED,
    /** 物流單號也用在另一張出貨單。 */
    TRACKING_NO_DUPLICATED,
    /** 有箱子還沒到這班車的門口。 */
    CARTONS_NOT_AT_DOOR,
    /** 有箱子還沒上車。 */
    CARTONS_NOT_LOADED
}
