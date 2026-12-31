package com.flowzati.archone.outbound.packing.domain.enums;

public enum PackingWorkStatus {
    IN_PROGRESS,
    COMPLETED,
    /** 訂單取消，箱子裡的貨已放回。 */
    CANCELLED
}
