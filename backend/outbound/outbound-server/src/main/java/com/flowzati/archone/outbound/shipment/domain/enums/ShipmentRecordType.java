package com.flowzati.archone.outbound.shipment.domain.enums;

public enum ShipmentRecordType {
    CREATED,
    RELEASED,
    /** 收回還沒開始揀的單，回到待放行。 */
    UNRELEASED,
    /** 調到佇列最前面。 */
    EXPEDITED,
    PICKED,
    PACKED,
    STAGED,
    HANDED_OVER,
    CANCELLED,
    CANCELLATION_REJECTED
}
