package com.flowzati.archone.outbound.dispatch.application.store;

import com.flowzati.archone.outbound.dispatch.domain.aggregate.ShipmentDispatch;
import java.util.Optional;
import java.util.UUID;

public interface ShipmentDispatchStore {

    Optional<ShipmentDispatch> findByShipmentId(UUID shipmentId);

    void save(ShipmentDispatch shipmentDispatch);
}
