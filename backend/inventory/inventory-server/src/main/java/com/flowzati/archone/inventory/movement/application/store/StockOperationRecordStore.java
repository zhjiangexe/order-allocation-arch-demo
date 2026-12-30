package com.flowzati.archone.inventory.movement.application.store;

import com.flowzati.archone.inventory.movement.application.result.StockOperationRecordView;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationRecord;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationSource;
import java.util.List;

/** 庫存作業的操作紀錄；只能新增。 */
public interface StockOperationRecordStore {

    /** 必須與作業狀態的改變在同一個交易內。 */
    void save(StockOperationRecord stockOperationRecord);

    /** 依發生順序。 */
    List<StockOperationRecordView> findBySource(StockOperationSource source);
}
