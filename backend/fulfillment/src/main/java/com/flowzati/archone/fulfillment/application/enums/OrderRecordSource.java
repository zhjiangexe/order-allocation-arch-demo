package com.flowzati.archone.fulfillment.application.enums;

/** 訂單的一筆操作紀錄由哪個模組記下。 */
public enum OrderRecordSource {
    ORDER,
    CANCELLATION,
    STOCK,
    SHIPMENT
}
