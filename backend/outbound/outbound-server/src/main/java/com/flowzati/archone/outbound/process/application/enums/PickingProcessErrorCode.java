package com.flowzati.archone.outbound.process.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

public enum PickingProcessErrorCode implements ErrorCode {
    PICKING_WORK_NOT_FOUND("OUTBOUND_PICKING_WORK_NOT_FOUND"),
    PICK_TASK_NOT_FOUND("OUTBOUND_PICK_TASK_NOT_FOUND"),
    /** 這張出貨單已申請取消或已取消，不能再揀。 */
    STOPPED_BY_CANCELLATION("OUTBOUND_PICKING_STOPPED_BY_CANCELLATION"),
    /** 數量必須等於要揀的數量；少揀與貨壞了的回報還沒有支援。 */
    QUANTITY_MISMATCH("OUTBOUND_PICKING_QUANTITY_MISMATCH"),
    /** 這個人手上還有一張沒揀完的工作。 */
    PICKER_HAS_UNFINISHED_WORK("OUTBOUND_PICKING_PICKER_HAS_UNFINISHED_WORK");

    private final String value;

    PickingProcessErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
