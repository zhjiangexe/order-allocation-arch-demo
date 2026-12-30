package com.flowzati.archone.fulfillment.application.enums;

/** 對 HTTP caller 穩定的取消受理結果，不暴露 Temporal 或 Outbound 的技術型別。 */
public enum FulfillmentCancellationStatus {
    ACCEPTED,
    ALREADY_REQUESTED,
    ALREADY_CANCELLED,
    REJECTED,
    CONFLICT
}
