package com.flowzati.archone.outbound.packing.domain.enums;

/** 箱子現在的狀態；之後的集貨與交運會在 {@code PACKED} 後面接下去。 */
public enum CartonStatus {
    /** 裝好了，在包裝區。 */
    PACKED,
    /** 包裝時拿掉的箱子；資料留著，不算進裝箱數量。 */
    REMOVED,
    /** 訂單取消。 */
    CANCELLED
}
