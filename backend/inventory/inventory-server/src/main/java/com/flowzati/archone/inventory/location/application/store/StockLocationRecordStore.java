package com.flowzati.archone.inventory.location.application.store;

import com.flowzati.archone.inventory.location.domain.valueobject.StockLocationRecord;
import java.util.List;
import java.util.UUID;

public interface StockLocationRecordStore {

    /** 與新增或修改在同一個交易內呼叫。 */
    void save(StockLocationRecord stockLocationRecord);

    /** 由新到舊。 */
    List<StockLocationRecord> findByLocation(UUID locationId);
}
