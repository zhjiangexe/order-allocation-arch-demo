package com.flowzati.archone.inbound.domain.enums;

/** 為什麼不再等下一車。 */
public enum ReceivingClosureType {
    /** 每個商品的良品都已到齊，系統自動結束。 */
    ALL_RECEIVED,
    /** 驗收或調整數量時，人員選擇「就這些了」。 */
    CONFIRMED_NO_MORE,
    /** 後來沒有再送，人員填寫原因結案。 */
    CLOSED_WITH_REASON
}
