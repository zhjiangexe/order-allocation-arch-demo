package com.flowzati.archone.inbound.application.enums;

/** 清單依「接下來要做什麼」篩選；一張入庫單可能同時符合好幾種。 */
public enum InboundOrderFilter {
    UNFINISHED,
    /** 預定今天或更早到倉，但還沒有車到倉。 */
    DUE,
    AWAITING_INSPECTION,
    AWAITING_PUTAWAY,
    NEEDS_ATTENTION,
    FINISHED
}
