package com.flowzati.archone.inventory.balance.application.store;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockRecord;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 庫存異動紀錄；只能新增。 */
public interface StockRecordStore {

    /** 必須與數量的改變在同一個交易內。 */
    void save(StockRecord stockRecord);

    Optional<StockRecord> findByReferenceId(UUID referenceId);

    /** 某座倉庫最近的紀錄，新的在前。 */
    List<StockRecord> findRecent(AccessibleOwners owners, UUID facilityId, int limit);
}
