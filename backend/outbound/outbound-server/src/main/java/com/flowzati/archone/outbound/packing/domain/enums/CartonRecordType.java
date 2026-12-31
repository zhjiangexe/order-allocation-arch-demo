package com.flowzati.archone.outbound.packing.domain.enums;

public enum CartonRecordType {
    PACKED,
    /** 改了物流單號或重量。 */
    SHIPPING_DETAILS_CHANGED,
    /** 放到門口，等著上車。 */
    STAGED,
    REMOVED,
    CANCELLED
}
