package com.flowzati.archone.inventory.movement.domain.enums;

public enum StockOperationRecordType {
    RESERVED,
    LOCATIONS_ASSIGNED,
    /** 出貨單收回：拿掉儲位，數量仍然保留。 */
    LOCATIONS_UNASSIGNED,
    /** 指定儲位時貨不夠，退回等待。 */
    RESERVATION_LOST,
    /** 訂單取消等原因，把保留或指定的庫存放掉；取消時已經揀走的不在內。 */
    UNRESERVED,
    /** 訂單取消時已經揀走，等待放回儲位；放回之前仍然占住庫存。 */
    HELD_FOR_PUTBACK,
    /** 放回儲位，空出來可以再答應給別的訂單。 */
    PUT_BACK;

    /** 這種紀錄要寫明是哪幾列庫存、各多少；其他動作都是整張單。 */
    public boolean recordsLines() {
        return this == LOCATIONS_ASSIGNED || this == HELD_FOR_PUTBACK || this == PUT_BACK;
    }
}
