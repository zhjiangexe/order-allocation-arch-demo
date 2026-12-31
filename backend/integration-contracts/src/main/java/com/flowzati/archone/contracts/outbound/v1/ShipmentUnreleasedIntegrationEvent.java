package com.flowzati.archone.contracts.outbound.v1;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.flowzati.archone.messaging.events.IntegrationEvent;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * 還沒開始揀的出貨單已收回，請 Inventory 把已指定的儲位拿掉；數量仍然保留，之後由人重新放行。
 *
 * <p>{@code waveId} 是收回前那一次放行的識別碼。
 */
public final class ShipmentUnreleasedIntegrationEvent extends IntegrationEvent {
    public static final String EVENT_TYPE = "ShipmentUnreleasedIntegrationEvent";
    public static final int CONTRACT_VERSION = 1;

    private final UUID shipmentId;
    private final UUID stockOperationId;
    private final UUID orderId;
    private final UUID waveId;
    private final Instant unreleasedAt;

    @JsonCreator
    public ShipmentUnreleasedIntegrationEvent(
            @JsonProperty("eventId") UUID eventId,
            @JsonProperty("shipmentId") UUID shipmentId,
            @JsonProperty("stockOperationId") UUID stockOperationId,
            @JsonProperty("orderId") UUID orderId,
            @JsonProperty("waveId") UUID waveId,
            @JsonProperty("unreleasedAt") Instant unreleasedAt) {
        super(eventId);
        this.shipmentId = Objects.requireNonNull(shipmentId, "Shipment ID is required");
        this.stockOperationId = Objects.requireNonNull(stockOperationId, "Stock operation ID is required");
        this.orderId = Objects.requireNonNull(orderId, "Order ID is required");
        this.waveId = Objects.requireNonNull(waveId, "Wave ID is required");
        this.unreleasedAt = Objects.requireNonNull(unreleasedAt, "Unrelease time is required");
    }

    public UUID getShipmentId() {
        return shipmentId;
    }

    public UUID getStockOperationId() {
        return stockOperationId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public UUID getWaveId() {
        return waveId;
    }

    public Instant getUnreleasedAt() {
        return unreleasedAt;
    }

    @Override
    public String eventType() {
        return EVENT_TYPE;
    }
}
