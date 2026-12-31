package com.flowzati.archone.orchestration.contract.workflow.order.invocation;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * 出貨單已放行，可以指定儲位。收回或退回等待後再次放行會再收到一次，是另一個波次。
 *
 * @param waveId 這一次放行的識別碼；升級前送出的 Signal 沒有這一項
 */
public record ShipmentReleasedInput(UUID orderId, UUID shipmentId, UUID waveId, Instant releasedAt) {

    public ShipmentReleasedInput {
        Objects.requireNonNull(orderId, "Order ID is required");
        Objects.requireNonNull(shipmentId, "Shipment ID is required");
        Objects.requireNonNull(releasedAt, "Release time is required");
    }
}
