package com.flowzati.archone.outbound.packing.application.store;

import com.flowzati.archone.outbound.packing.domain.aggregate.PackingWork;
import java.util.Optional;
import java.util.UUID;

public interface PackingWorkStore {

    Optional<PackingWork> findByShipmentId(UUID shipmentId);

    /**
     * 讀出並鎖住這份包裝工作，直到交易結束。
     *
     * <p>建箱、移除箱子與完成包裝都先呼叫它：同一張單一次只處理一個，核對數量時不會漏掉同時建立的箱子。
     */
    Optional<PackingWork> lockByShipmentId(UUID shipmentId);

    void save(PackingWork packingWork);
}
