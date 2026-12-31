package com.flowzati.archone.outbound.packing.application.store;

import com.flowzati.archone.outbound.packing.application.result.CartonRecordView;
import com.flowzati.archone.outbound.packing.domain.valueobject.CartonRecord;
import java.util.List;
import java.util.UUID;

/** 箱子的異動紀錄；只能新增。 */
public interface CartonRecordStore {

    /** 必須與箱子的改變在同一個交易內。 */
    void saveAll(List<CartonRecord> cartonRecords);

    /** 依發生順序。 */
    List<CartonRecordView> findByCartonId(UUID cartonId);
}
