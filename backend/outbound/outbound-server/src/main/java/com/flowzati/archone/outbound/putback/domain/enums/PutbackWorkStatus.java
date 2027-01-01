package com.flowzati.archone.outbound.putback.domain.enums;

public enum PutbackWorkStatus {
    /** 還沒回報找到貨；出貨單仍在取消中。 */
    FINDING,
    /** 貨找到了、出貨單已取消，等人搬回儲位。 */
    PUTTING_BACK,
    COMPLETED
}
