package com.flowzati.archone.logisticsdata.application.store;

import com.flowzati.archone.logisticsdata.domain.valueobject.CarrierRecord;
import java.util.List;
import java.util.UUID;

public interface CarrierRecordStore {

    /** 與新增或修改在同一個交易內呼叫。 */
    void save(CarrierRecord carrierRecord);

    /** 由新到舊。 */
    List<CarrierRecord> findByCarrier(UUID carrierId);
}
