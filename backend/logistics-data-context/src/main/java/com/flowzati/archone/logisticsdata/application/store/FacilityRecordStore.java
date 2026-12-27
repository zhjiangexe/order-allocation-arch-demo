package com.flowzati.archone.logisticsdata.application.store;

import com.flowzati.archone.logisticsdata.domain.valueobject.FacilityRecord;
import java.util.List;
import java.util.UUID;

public interface FacilityRecordStore {

    /** 與新增或修改在同一個交易內呼叫。 */
    void save(FacilityRecord facilityRecord);

    /** 由新到舊。 */
    List<FacilityRecord> findByFacility(UUID facilityId);
}
