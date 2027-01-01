package com.flowzati.archone.outbound.picking.domain.enums;

/** 為什麼拿到的比要拿的少。 */
public enum PickShortageReason {
    /** 儲位上找不到。 */
    NOT_FOUND,
    /** 找到了，但貨壞掉不能出。 */
    DAMAGED
}
