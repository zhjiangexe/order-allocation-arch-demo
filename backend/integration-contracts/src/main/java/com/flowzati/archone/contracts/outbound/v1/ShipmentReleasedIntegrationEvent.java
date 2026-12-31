package com.flowzati.archone.contracts.outbound.v1;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.flowzati.archone.messaging.events.IntegrationEvent;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * 出貨單已放行，請 Inventory 決定從哪些儲位拿貨。
 *
 * <p>{@code waveId} 是這一次放行的識別碼；升級前送出的事件沒有這一項。
 */
public final class ShipmentReleasedIntegrationEvent extends IntegrationEvent {
    public static final String EVENT_TYPE = "ShipmentReleasedIntegrationEvent";
    public static final int CONTRACT_VERSION = 1;

    private final UUID shipmentId;
    private final UUID stockOperationId;
    private final UUID orderId;
    private final UUID waveId;
    private final Instant releasedAt;

    @JsonCreator
    public ShipmentReleasedIntegrationEvent(
            @JsonProperty("eventId") UUID eventId,
            @JsonProperty("shipmentId") UUID shipmentId,
            @JsonProperty("stockOperationId") UUID stockOperationId,
            @JsonProperty("orderId") UUID orderId,
            @JsonProperty("waveId") UUID waveId,
            @JsonProperty("releasedAt") Instant releasedAt) {
        super(eventId);
        this.shipmentId = Objects.requireNonNull(shipmentId, "Shipment ID is required");
        this.stockOperationId = Objects.requireNonNull(stockOperationId, "Stock operation ID is required");
        this.orderId = Objects.requireNonNull(orderId, "Order ID is required");
        this.waveId = waveId;
        this.releasedAt = Objects.requireNonNull(releasedAt, "Release time is required");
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

    public Instant getReleasedAt() {
        return releasedAt;
    }

    @Override
    public String eventType() {
        return EVENT_TYPE;
    }
}
