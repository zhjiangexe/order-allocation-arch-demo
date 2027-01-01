package com.flowzati.archone.contracts.inventory.v1;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.flowzati.archone.messaging.events.IntegrationEvent;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** 要指定儲位或每天檢查時貨已不夠，整張單退回等待；重新保留後會再收到 {@link OrderStockReservedIntegrationEvent}。 */
public final class OrderStockReservationLostIntegrationEvent extends IntegrationEvent {
    public static final String EVENT_TYPE = "OrderStockReservationLostIntegrationEvent";
    public static final int CONTRACT_VERSION = 1;

    private final UUID stockOperationId;
    private final UUID orderId;
    private final Instant lostAt;

    @JsonCreator
    public OrderStockReservationLostIntegrationEvent(
            @JsonProperty("eventId") UUID eventId,
            @JsonProperty("stockOperationId") UUID stockOperationId,
            @JsonProperty("orderId") UUID orderId,
            @JsonProperty("lostAt") Instant lostAt) {
        super(eventId);
        this.stockOperationId = Objects.requireNonNull(stockOperationId, "Stock operation ID is required");
        this.orderId = Objects.requireNonNull(orderId, "Order ID is required");
        this.lostAt = Objects.requireNonNull(lostAt, "Reservation lost time is required");
    }

    public UUID getStockOperationId() {
        return stockOperationId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public Instant getLostAt() {
        return lostAt;
    }

    @Override
    public String eventType() {
        return EVENT_TYPE;
    }
}
