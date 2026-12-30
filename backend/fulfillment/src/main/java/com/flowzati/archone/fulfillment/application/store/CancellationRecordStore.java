package com.flowzati.archone.fulfillment.application.store;

import com.flowzati.archone.fulfillment.application.result.CancellationRecordView;
import com.flowzati.archone.fulfillment.application.state.CancellationRecord;
import java.util.List;
import java.util.UUID;

/** 訂單取消申請的操作紀錄；只能新增。 */
public interface CancellationRecordStore {

    /** 同一次申請重送時，只留第一筆。 */
    void save(CancellationRecord cancellationRecord);

    /** 依發生順序。 */
    List<CancellationRecordView> findByOrderId(UUID orderId);
}
