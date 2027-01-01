package com.flowzati.archone.inventory.movement.domain.enums;

public enum PickShortageReason {
    /** 儲位上找不到。 */
    NOT_FOUND,
    /** 找到了，但貨壞掉不能出。 */
    DAMAGED
}
