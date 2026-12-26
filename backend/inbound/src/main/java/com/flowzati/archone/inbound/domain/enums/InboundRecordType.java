package com.flowzati.archone.inbound.domain.enums;

/** 操作紀錄的種類；庫存更新的結果與逾時由系統記錄，其餘由人員操作。 */
public enum InboundRecordType {
    ORDER_CREATED,
    NOTE_CHANGED,
    ORDER_CANCELLED,
    ARRIVAL_CONFIRMED,
    ARRIVAL_WITHDRAWN,
    INSPECTED,
    REINSPECTED,
    ACCEPTED_QUANTITY_ADJUSTED,
    PUTAWAY_CONFIRMED,
    PUTAWAY_CLOSED,
    /** 不再等下一車，包含系統因到齊而自動決定。 */
    RECEIVING_CLOSED,
    /** 先前因到齊而自動結束，更正數量後又繼續等下一車。 */
    RECEIVING_REOPENED,
    STOCK_UPDATED,
    STOCK_UPDATE_OVERDUE,
    STOCK_UPDATE_RETRIED
}
