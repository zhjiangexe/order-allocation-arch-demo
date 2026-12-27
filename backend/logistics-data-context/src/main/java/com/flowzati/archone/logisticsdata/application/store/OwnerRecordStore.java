package com.flowzati.archone.logisticsdata.application.store;

import com.flowzati.archone.logisticsdata.domain.valueobject.OwnerRecord;
import java.util.List;
import java.util.UUID;

public interface OwnerRecordStore {

    /** 與新增或修改在同一個交易內呼叫。 */
    void save(OwnerRecord ownerRecord);

    /** 由新到舊。 */
    List<OwnerRecord> findByOwner(UUID ownerId);
}
