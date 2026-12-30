package com.flowzati.archone.outbound.api.shipment;

import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;

/** Internal Outbound shipment query contract shared by local and remote callers. */
public interface OutboundShipmentQueryApi {

    @GetExchange("/internal/outbound/shipments")
    List<OutboundShipmentView> findByOrderId(@RequestParam("orderId") UUID orderId);
}
