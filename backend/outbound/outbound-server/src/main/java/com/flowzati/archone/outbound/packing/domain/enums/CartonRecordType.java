package com.flowzati.archone.outbound.packing.domain.enums;

public enum CartonRecordType {
    PACKED,
    /** 改了物流單號或重量。 */
    SHIPPING_DETAILS_CHANGED,
    /** 放到門口，等著上車。 */
    STAGED,
    /** 上車。 */
    LOADED,
    /** 從車上搬下來。 */
    UNLOADED,
    REMOVED,
    CANCELLED
}
