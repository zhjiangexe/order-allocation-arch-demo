package com.flowzati.archone.inventory.balance.domain.enums;

/** 現有數量為什麼改變。 */
public enum StockRecordType {
    RECEIVED,
    SHIPPED,
    QUANTITY_CORRECTED,
    LOCATION_CORRECTED,
    EXPIRY_CORRECTED
}
