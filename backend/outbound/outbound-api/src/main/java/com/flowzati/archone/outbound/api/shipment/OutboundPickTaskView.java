package com.flowzati.archone.outbound.api.shipment;

import java.time.Instant;
import java.util.UUID;

public record OutboundPickTaskView(
        UUID pickTaskId,
        UUID orderLineId,
        UUID moveId,
        String skuCode,
        UUID sourceLocationId,
        int requestedQuantity,
        int pickedQuantity,
        String status,
        Instant confirmedAt) {}
