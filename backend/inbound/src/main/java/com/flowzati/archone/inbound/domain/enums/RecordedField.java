package com.flowzati.archone.inbound.domain.enums;

/** 之後可能再改變、因此要記下改前與改後的內容。 */
public enum RecordedField {
    NOTE,
    ACCEPTED_QUANTITY,
    DAMAGED_QUANTITY,
    /** 值是 {@link ReceivingClosureType} 的名稱；沒有值代表還在等下一車。 */
    RECEIVING_CLOSURE
}
