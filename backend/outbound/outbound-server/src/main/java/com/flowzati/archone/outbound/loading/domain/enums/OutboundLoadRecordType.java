package com.flowzati.archone.outbound.loading.domain.enums;

public enum OutboundLoadRecordType {
    OPENED,
    /** 改了門口或預計離開時間。 */
    CHANGED,
    SHIPMENT_ADDED,
    SHIPMENT_REMOVED,
    /** 停止加箱。 */
    LOADING_CLOSED,
    HANDED_OVER,
    CANCELLED
}
