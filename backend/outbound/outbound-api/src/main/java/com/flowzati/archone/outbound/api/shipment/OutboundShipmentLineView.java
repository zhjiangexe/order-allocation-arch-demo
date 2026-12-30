package com.flowzati.archone.outbound.api.shipment;

import java.util.UUID;

public record OutboundShipmentLineView(
        UUID orderLineId, UUID moveId, String skuCode, UUID sourceLocationId, int quantity) {}
