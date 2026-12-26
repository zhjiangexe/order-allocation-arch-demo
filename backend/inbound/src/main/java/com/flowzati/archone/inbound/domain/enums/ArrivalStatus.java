package com.flowzati.archone.inbound.domain.enums;

public enum ArrivalStatus {
    /** 待驗收。 */
    AWAITING_INSPECTION,
    /** 待上架。 */
    AWAITING_PUTAWAY,
    /** 上架中。 */
    PUTTING_AWAY,
    /** 入庫處理中：上架完成，等待庫存增加。 */
    STOCK_UPDATING,
    /** 已入庫。 */
    STOCKED,
    /** 已結束，未入庫。 */
    CLOSED_WITHOUT_STOCK,
    /** 已撤回：按錯單，不列入任何計算。 */
    WITHDRAWN
}
