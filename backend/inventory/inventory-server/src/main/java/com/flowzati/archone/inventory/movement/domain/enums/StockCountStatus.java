package com.flowzati.archone.inventory.movement.domain.enums;

/** 一次數量結果的處理狀況。 */
public enum StockCountStatus {
    /** 差太多，等另一個人確認。 */
    AWAITING_CONFIRMATION,
    /** 已經照數到的結果更正庫存。 */
    APPLIED,
    /** 另一個人要求重數。 */
    REJECTED
}
