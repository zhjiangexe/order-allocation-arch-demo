package com.flowzati.archone.ordering.application.store;

import com.flowzati.archone.ordering.application.result.OrderRecordView;
import com.flowzati.archone.ordering.domain.valueobject.OrderRecord;
import java.util.List;
import java.util.UUID;

/** 訂單的操作紀錄；只能新增。 */
public interface OrderRecordStore {

    /** 必須與訂單狀態的改變在同一個交易內。同一次取消申請重複被拒絕時，只留第一筆。 */
    void save(OrderRecord orderRecord);

    /** 依發生順序。 */
    List<OrderRecordView> findByOrderId(UUID orderId);
}
