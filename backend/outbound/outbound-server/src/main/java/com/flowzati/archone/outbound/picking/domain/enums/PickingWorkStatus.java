package com.flowzati.archone.outbound.picking.domain.enums;

public enum PickingWorkStatus {
    OPEN,
    IN_PROGRESS,
    /** 缺貨停下來，不在任何人手上；補到貨後可以再領。 */
    PAUSED,
    COMPLETED,
    CANCELLED
}
