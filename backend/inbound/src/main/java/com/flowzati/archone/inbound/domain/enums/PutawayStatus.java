package com.flowzati.archone.inbound.domain.enums;

public enum PutawayStatus {
    /** 庫存更新中。 */
    STOCK_UPDATING,
    /** 需要處理：超過期限仍未加進庫存。之後才加進庫存時仍會變成已入庫存。 */
    NEEDS_ATTENTION,
    /** 已加進庫存。 */
    STOCKED
}
