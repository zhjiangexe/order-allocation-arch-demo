package com.flowzati.archone.outbound.process.application.enums;

import com.flowzati.archone.foundation.error.ErrorCode;

/** 出貨單加入或移出班車時被拒絕的原因。 */
public enum LoadShipmentErrorCode implements ErrorCode {
    /** 出貨單的怎麼送或物流商與這班車不同。 */
    DELIVERY_MISMATCH("OUTBOUND_LOAD_DELIVERY_MISMATCH"),
    /** 選到的出貨單都已經在別班車上、已取消或已交運。 */
    NO_ADDABLE_SHIPMENT("OUTBOUND_LOAD_NO_ADDABLE_SHIPMENT"),
    /** 這張出貨單不在這班車上。 */
    SHIPMENT_NOT_ON_LOAD("OUTBOUND_LOAD_SHIPMENT_NOT_ON_LOAD"),
    /** 已經有箱子放到門口，不能直接移出。 */
    SHIPMENT_HAS_STAGED_CARTONS("OUTBOUND_LOAD_SHIPMENT_HAS_STAGED_CARTONS");

    private final String value;

    LoadShipmentErrorCode(String value) {
        this.value = value;
    }

    @Override
    public String value() {
        return value;
    }
}
