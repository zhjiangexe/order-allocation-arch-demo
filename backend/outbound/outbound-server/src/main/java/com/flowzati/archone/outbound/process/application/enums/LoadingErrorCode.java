package com.flowzati.archone.outbound.process.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

/** 掃箱上車、停止加箱、交接或取消班車時被拒絕的原因。 */
public enum LoadingErrorCode implements ErrorCode {
    /** 這座倉庫沒有這個箱號。 */
    CARTON_NOT_FOUND("OUTBOUND_LOADING_CARTON_NOT_FOUND"),
    /** 箱子在包裝時已經移除。 */
    CARTON_REMOVED("OUTBOUND_LOADING_CARTON_REMOVED"),
    /** 這一箱的出貨單不在這班車上。 */
    CARTON_NOT_ON_LOAD("OUTBOUND_LOADING_CARTON_NOT_ON_LOAD"),
    /** 車上一箱都沒有，不用交接；要取消班車。 */
    NOTHING_LOADED("OUTBOUND_LOADING_NOTHING_LOADED"),
    /** 車上還有箱子，不能取消班車。 */
    CARTONS_ON_LOAD("OUTBOUND_LOADING_CARTONS_ON_LOAD"),
    /** 停止加箱後才有交接清單。 */
    MANIFEST_NOT_READY("OUTBOUND_LOADING_MANIFEST_NOT_READY");

    private final String value;

    LoadingErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
