package com.flowzati.archone.outbound.process.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

/** 掃箱子放到門口時被拒絕的原因。 */
public enum CartonStagingErrorCode implements ErrorCode {
    /** 這座倉庫沒有這個箱號。 */
    CARTON_NOT_FOUND("OUTBOUND_STAGING_CARTON_NOT_FOUND"),
    /** 箱子在包裝時已經移除。 */
    CARTON_REMOVED("OUTBOUND_STAGING_CARTON_REMOVED"),
    /** 這張出貨單已申請取消或已取消。 */
    STOPPED_BY_CANCELLATION("OUTBOUND_STAGING_STOPPED_BY_CANCELLATION"),
    /** 整張單還沒包裝完成。 */
    PACKING_NOT_COMPLETED("OUTBOUND_STAGING_PACKING_NOT_COMPLETED"),
    /** 這張出貨單已經交運。 */
    CLOSED("OUTBOUND_STAGING_CLOSED"),
    /** 這張出貨單還沒排進班車，不知道要放哪個門口。 */
    SHIPMENT_NOT_ON_LOAD("OUTBOUND_STAGING_SHIPMENT_NOT_ON_LOAD"),
    /** 箱子已經上車了。 */
    ALREADY_LOADED("OUTBOUND_STAGING_ALREADY_LOADED"),
    /** 掃到的不是這班車的門口。 */
    WRONG_DOCK_DOOR("OUTBOUND_STAGING_WRONG_DOCK_DOOR");

    private final String value;

    CartonStagingErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
