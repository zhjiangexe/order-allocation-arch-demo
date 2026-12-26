package com.flowzati.archone.inbound.domain.enums;

public enum InboundOrderStatus {
    /** 待到倉。 */
    AWAITING_ARRIVAL,
    /** 收貨中：有車已到倉，尚未全部處理完。 */
    RECEIVING,
    /** 部分到倉：至少驗收過一車，還會再送。 */
    PARTIALLY_ARRIVED,
    /** 已入庫：上架的貨都已加進庫存。 */
    COMPLETED,
    /** 已結束，未入庫：沒有任何良品上架。 */
    CLOSED_WITHOUT_STOCK,
    /** 已取消。 */
    CANCELLED
}
