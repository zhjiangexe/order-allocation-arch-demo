package com.flowzati.archone.outbound.loading.domain.enums;

public enum OutboundLoadStatus {
    /** 可以加單、換門口與上車。 */
    OPEN,
    /** 停止加箱，等司機簽名後確認交接。 */
    LOADING_CLOSED,
    /** 已經交給物流商、司機或取貨人。 */
    HANDED_OVER,
    /** 沒有用到。 */
    CANCELLED
}
