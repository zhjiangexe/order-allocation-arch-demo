package com.flowzati.archone.inventory.movement.application.enums;

public enum StockOperationCancellationStatus {
    CANCELLED,
    /** 已指定儲位，貨可能已經被拿走；等倉庫回報哪些揀走了再取消。 */
    AWAITING_WAREHOUSE,
    /** 貨已經出倉。 */
    NOT_CANCELLABLE
}
