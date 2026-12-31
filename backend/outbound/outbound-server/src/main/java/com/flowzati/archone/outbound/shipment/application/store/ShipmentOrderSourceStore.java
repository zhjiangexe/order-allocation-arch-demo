package com.flowzati.archone.outbound.shipment.application.store;

import com.flowzati.archone.outbound.shipment.application.result.ShipmentOrderSource;
import java.util.Optional;
import java.util.UUID;

/** Ordering 提供給 Outbound 的唯讀來源；出貨單只在建立時讀一次並記下。 */
public interface ShipmentOrderSourceStore {

    Optional<ShipmentOrderSource> findByOrderId(UUID orderId);
}
