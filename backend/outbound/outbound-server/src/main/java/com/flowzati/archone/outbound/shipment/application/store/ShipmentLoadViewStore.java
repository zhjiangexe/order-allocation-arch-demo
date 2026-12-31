package com.flowzati.archone.outbound.shipment.application.store;

import com.flowzati.archone.outbound.shipment.application.result.ShipmentLoadView;
import java.util.Optional;
import java.util.UUID;

/** 訂單頁用的班車資訊；只讀。 */
public interface ShipmentLoadViewStore {

    /** 這張出貨單排在哪班車上；還沒排時是空的。 */
    Optional<ShipmentLoadView> findByShipmentId(UUID shipmentId);
}
