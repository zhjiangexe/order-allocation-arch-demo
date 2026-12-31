package com.flowzati.archone.outbound.packing.application.store;

import com.flowzati.archone.outbound.packing.domain.valueobject.CarrierRequirements;
import java.util.Optional;
import java.util.UUID;

/** Logistics Data 發布給 Outbound 的物流商要求；只讀。 */
public interface PackingCarrierSourceStore {

    Optional<CarrierRequirements> findByCarrierId(UUID carrierId);
}
