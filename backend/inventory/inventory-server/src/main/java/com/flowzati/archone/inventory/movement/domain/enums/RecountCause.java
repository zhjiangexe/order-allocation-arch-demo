package com.flowzati.archone.inventory.movement.domain.enums;

/** 為什麼要複查一格。 */
public enum RecountCause {
    /** 揀貨時儲位上找不到。 */
    NOT_FOUND,
    /** 揀貨時發現貨壞了。 */
    DAMAGED,
    /** 訂單取消後，已揀的貨找不到或放不回去。 */
    UNRETURNED,
    /** 倉庫人員發現數量和帳上不同。 */
    REQUESTED
}
