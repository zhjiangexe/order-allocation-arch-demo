package com.flowzati.archone.inventory.movement.domain.enums;

public enum StockOperationRecordType {
    RESERVED,
    LOCATIONS_ASSIGNED,
    /** 指定儲位時貨不夠，退回等待。 */
    RESERVATION_LOST,
    /** 訂單取消等原因，把保留或指定的庫存全部放掉。 */
    UNRESERVED
}
