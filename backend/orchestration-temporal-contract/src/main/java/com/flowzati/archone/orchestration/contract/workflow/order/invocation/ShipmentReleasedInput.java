package com.flowzati.archone.orchestration.contract.workflow.order.invocation;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** 出貨單已放行，可以指定儲位；退回等待後再次放行會再收到一次，{@code releasedAt} 較晚。 */
public record ShipmentReleasedInput(UUID orderId, UUID shipmentId, Instant releasedAt) {

    public ShipmentReleasedInput {
        Objects.requireNonNull(orderId, "Order ID is required");
        Objects.requireNonNull(shipmentId, "Shipment ID is required");
        Objects.requireNonNull(releasedAt, "Release time is required");
    }
}
