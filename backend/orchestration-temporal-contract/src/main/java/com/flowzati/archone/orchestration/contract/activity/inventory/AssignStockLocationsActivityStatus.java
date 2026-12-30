package com.flowzati.archone.orchestration.contract.activity.inventory;

public enum AssignStockLocationsActivityStatus {
    /** 已決定儲位。 */
    ASSIGNED,
    /** 貨不夠，整張單退回等待；重新保留後會再通知流程。 */
    WAITING_FOR_STOCK,
    /** 這張單已取消或已出貨。 */
    CLOSED
}
