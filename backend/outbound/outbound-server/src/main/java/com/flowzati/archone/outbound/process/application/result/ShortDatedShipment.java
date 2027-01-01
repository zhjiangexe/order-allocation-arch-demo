package com.flowzati.archone.outbound.process.application.result;

import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** 有不夠新鮮的貨、在等貨主決定的出貨單。 */
public record ShortDatedShipment(
        UUID shipmentId,
        UUID orderId,
        String externalOrderNo,
        UUID facilityId,
        ShipmentStatus status,
        Instant dispatchBy,
        List<ShortDatedGoods> goods) {

    public ShortDatedShipment {
        goods = List.copyOf(goods);
    }
}
