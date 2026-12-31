package com.flowzati.archone.logisticsdata.application.store;

import com.flowzati.archone.logisticsdata.domain.aggregate.Carrier;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CarrierStore {

    void save(Carrier carrier);

    Optional<Carrier> findById(UUID carrierId);

    /** 鎖住這家物流商，直到交易結束。 */
    Optional<Carrier> findByIdForUpdate(UUID carrierId);

    Optional<Carrier> findByCode(String code);

    /** 全部物流商，包含已停用的，以代碼遞增排序。 */
    List<Carrier> findAll();
}
