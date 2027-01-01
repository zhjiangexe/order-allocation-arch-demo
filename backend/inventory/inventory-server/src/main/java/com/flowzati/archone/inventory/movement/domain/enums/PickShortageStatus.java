package com.flowzati.archone.inventory.movement.domain.enums;

public enum PickShortageStatus {
    /** 別格也沒有，等補貨。 */
    WAITING,
    /** 已經改從別格拿。 */
    REASSIGNED,
    /** 訂單取消，不用再補。 */
    CANCELLED
}
