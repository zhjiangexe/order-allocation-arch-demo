package com.flowzati.archone.contracts.inventory.v1;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.flowzati.archone.messaging.events.IntegrationEvent;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** 揀貨時缺的數量已經改從別的儲位拿；每個儲位加效期一筆。 */
public final class PickShortageReassignedIntegrationEvent extends IntegrationEvent {
    public static final String EVENT_TYPE = "PickShortageReassignedIntegrationEvent";
    public static final int CONTRACT_VERSION = 1;

    /** 缺貨的那一筆揀貨。 */
    private final UUID pickTaskId;

    private final UUID stockOperationId;
    private final UUID orderId;
    private final List<Pick> picks;
    private final Instant reassignedAt;

    @JsonCreator
    public PickShortageReassignedIntegrationEvent(
            @JsonProperty("eventId") UUID eventId,
            @JsonProperty("pickTaskId") UUID pickTaskId,
            @JsonProperty("stockOperationId") UUID stockOperationId,
            @JsonProperty("orderId") UUID orderId,
            @JsonProperty("picks") List<Pick> picks,
            @JsonProperty("reassignedAt") Instant reassignedAt) {
        super(eventId);
        this.pickTaskId = Objects.requireNonNull(pickTaskId, "Pick task ID is required");
        this.stockOperationId = Objects.requireNonNull(stockOperationId, "Stock operation ID is required");
        this.orderId = Objects.requireNonNull(orderId, "Order ID is required");
        this.reassignedAt = Objects.requireNonNull(reassignedAt, "Reassignment time is required");
        this.picks = List.copyOf(Objects.requireNonNull(picks, "Picks are required"));
        if (this.picks.isEmpty()) {
            throw new IllegalArgumentException("Reassignment requires at least one location");
        }
    }

    public UUID getPickTaskId() {
        return pickTaskId;
    }

    public UUID getStockOperationId() {
        return stockOperationId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public List<Pick> getPicks() {
        return picks;
    }

    public Instant getReassignedAt() {
        return reassignedAt;
    }

    @Override
    public String eventType() {
        return EVENT_TYPE;
    }

    /**
     * @param expiryDate 要拿的效期；沒有效期的商品為 {@code null}
     * @param mixedExpiry 這個儲位同一個商品還有別的效期，拿的時候要確認效期
     */
    public record Pick(UUID locationId, int quantity, LocalDate expiryDate, boolean mixedExpiry) {
        @JsonCreator
        public Pick(
                @JsonProperty("locationId") UUID locationId,
                @JsonProperty("quantity") int quantity,
                @JsonProperty("expiryDate") LocalDate expiryDate,
                @JsonProperty("mixedExpiry") boolean mixedExpiry) {
            this.locationId = Objects.requireNonNull(locationId, "Location ID is required");
            if (quantity <= 0) {
                throw new IllegalArgumentException("Pick quantity must be positive");
            }
            this.quantity = quantity;
            this.expiryDate = expiryDate;
            this.mixedExpiry = mixedExpiry;
        }
    }
}
