package com.flowzati.archone.fulfillment.application.enums;

public enum CancellationRecordType {
    REQUESTED,
    /** 沒有送到其他模組就被拒絕；送到之後的拒絕由拒絕的模組記錄。 */
    REJECTED
}
