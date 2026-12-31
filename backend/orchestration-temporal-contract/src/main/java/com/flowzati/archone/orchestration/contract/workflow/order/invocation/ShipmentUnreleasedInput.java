package com.flowzati.archone.orchestration.contract.workflow.order.invocation;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * 還沒開始揀的出貨單已收回，要把已指定的儲位拿掉，並等人重新放行。
 *
 * @param waveId 收回前那一次放行的識別碼
 */
public record ShipmentUnreleasedInput(UUID orderId, UUID shipmentId, UUID waveId, Instant unreleasedAt) {

    public ShipmentUnreleasedInput {
        Objects.requireNonNull(orderId, "Order ID is required");
        Objects.requireNonNull(shipmentId, "Shipment ID is required");
        Objects.requireNonNull(waveId, "Wave ID is required");
        Objects.requireNonNull(unreleasedAt, "Unrelease time is required");
    }
}
