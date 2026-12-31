package com.flowzati.archone.outbound.shipment.domain.enums;

public enum ShipmentRecordType {
    CREATED,
    RELEASED,
    /** 收回還沒開始揀的單，回到待放行。 */
    UNRELEASED,
    /** 調到佇列最前面。 */
    EXPEDITED,
    PICKING_STARTED,
    /** 還沒揀完的工作換人接手。 */
    PICKING_TAKEN_OVER,
    PICKED,
    PACKING_STARTED,
    PACKED,
    STAGED,
    HANDED_OVER,
    CANCELLED,
    CANCELLATION_REJECTED
}
