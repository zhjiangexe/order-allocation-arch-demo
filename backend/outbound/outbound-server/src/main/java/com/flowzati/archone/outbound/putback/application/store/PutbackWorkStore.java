package com.flowzati.archone.outbound.putback.application.store;

import com.flowzati.archone.outbound.putback.domain.aggregate.PutbackWork;
import java.util.Optional;
import java.util.UUID;

public interface PutbackWorkStore {

    void create(PutbackWork work);

    /** 更新進度；要先鎖住這張工作。 */
    void save(PutbackWork work);

    /** 鎖住這張工作，直到交易結束；同一張單的回報與放回一次只處理一個。 */
    Optional<PutbackWork> findByIdForUpdate(UUID putbackWorkId);

    Optional<UUID> findIdByShipmentId(UUID shipmentId);
}
