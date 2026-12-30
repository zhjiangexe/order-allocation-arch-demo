package com.flowzati.archone.inventory.allocation.application.enums;

/** 派工時指定儲位的結果。 */
public enum StockAssignmentOutcome {
    /** 已決定從哪些儲位拿。 */
    ASSIGNED,
    /** 貨不夠，整張單退回等待。 */
    WAITING_FOR_STOCK,
    /** 這張單已取消或已出貨，不需要指定。 */
    CLOSED
}
