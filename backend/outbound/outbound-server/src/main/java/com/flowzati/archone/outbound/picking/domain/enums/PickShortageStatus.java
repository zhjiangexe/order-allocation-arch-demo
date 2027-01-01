package com.flowzati.archone.outbound.picking.domain.enums;

/** 缺的數量怎麼辦；由 Inventory 回覆。 */
public enum PickShortageStatus {
    /** 正在找別格的貨。 */
    FINDING,
    /** 已改從別格拿，另外有新的揀貨任務。 */
    REASSIGNED,
    /** 別格也沒有，等補貨。 */
    WAITING_FOR_STOCK
}
