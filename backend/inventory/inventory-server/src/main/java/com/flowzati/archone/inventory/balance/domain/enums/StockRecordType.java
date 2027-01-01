package com.flowzati.archone.inventory.balance.domain.enums;

/** 現有數量為什麼改變。 */
public enum StockRecordType {
    RECEIVED,
    SHIPPED,
    /** 取消的訂單把已揀的貨放到別的儲位；放回原儲位時現有數量不變，不會有紀錄。 */
    PUT_BACK,
    /** 複查數到的和帳上不同。 */
    RECOUNTED,
    LOCATION_CORRECTED,
    EXPIRY_CORRECTED
}
