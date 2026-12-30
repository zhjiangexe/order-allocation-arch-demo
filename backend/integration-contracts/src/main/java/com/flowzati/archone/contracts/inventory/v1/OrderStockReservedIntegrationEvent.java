package com.flowzati.archone.contracts.inventory.v1;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.flowzati.archone.messaging.events.IntegrationEvent;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 整張訂單要的數量都已保留，可以建立出貨單；此時還沒決定從哪個儲位拿。
 *
 * <p>退回等待後重新保留會再發布一次，{@code stockOperationId} 不變、{@code reservedAt} 不同。
 */
public final class OrderStockReservedIntegrationEvent extends IntegrationEvent {
    public static final String EVENT_TYPE = "OrderStockReservedIntegrationEvent";
    public static final int CONTRACT_VERSION = 1;

    private final UUID stockOperationId;
    private final UUID orderId;
    private final UUID ownerId;
    private final UUID facilityId;
    private final List<ReservedMove> moves;
    private final Instant dispatchBy;
    private final int releasePriority;
    private final Instant reservedAt;

    @JsonCreator
    public OrderStockReservedIntegrationEvent(
            @JsonProperty("eventId") UUID eventId,
            @JsonProperty("stockOperationId") UUID stockOperationId,
            @JsonProperty("orderId") UUID orderId,
            @JsonProperty("ownerId") UUID ownerId,
            @JsonProperty("facilityId") UUID facilityId,
            @JsonProperty("moves") List<ReservedMove> moves,
            @JsonProperty("dispatchBy") Instant dispatchBy,
            @JsonProperty("releasePriority") int releasePriority,
            @JsonProperty("reservedAt") Instant reservedAt) {
        super(eventId);
        this.stockOperationId = Objects.requireNonNull(stockOperationId, "Stock operation ID is required");
        this.orderId = Objects.requireNonNull(orderId, "Order ID is required");
        this.ownerId = Objects.requireNonNull(ownerId, "Owner ID is required");
        this.facilityId = Objects.requireNonNull(facilityId, "Facility ID is required");
        this.moves = List.copyOf(Objects.requireNonNull(moves, "Reserved moves are required"));
        this.dispatchBy = Objects.requireNonNull(dispatchBy, "Dispatch deadline is required");
        this.releasePriority = releasePriority;
        this.reservedAt = Objects.requireNonNull(reservedAt, "Reservation time is required");
        HashSet<UUID> moveIds = new HashSet<>();
        if (this.moves.isEmpty() || this.moves.stream().anyMatch(move -> !moveIds.add(move.moveId()))) {
            throw new IllegalArgumentException("Order reservation requires unique moves");
        }
        if (releasePriority < 0 || releasePriority > 100) {
            throw new IllegalArgumentException("Release priority must be between 0 and 100");
        }
    }

    public UUID getStockOperationId() {
        return stockOperationId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public UUID getFacilityId() {
        return facilityId;
    }

    public List<ReservedMove> getMoves() {
        return moves;
    }

    public Instant getDispatchBy() {
        return dispatchBy;
    }

    public int getReleasePriority() {
        return releasePriority;
    }

    public Instant getReservedAt() {
        return reservedAt;
    }

    @Override
    public String eventType() {
        return EVENT_TYPE;
    }

    public record ReservedMove(UUID orderLineId, UUID moveId, String skuCode, int quantity) {
        @JsonCreator
        public ReservedMove(
                @JsonProperty("orderLineId") UUID orderLineId,
                @JsonProperty("moveId") UUID moveId,
                @JsonProperty("skuCode") String skuCode,
                @JsonProperty("quantity") int quantity) {
            if (orderLineId == null || moveId == null || skuCode == null || skuCode.isBlank() || quantity <= 0) {
                throw new IllegalArgumentException("Reserved move requires source line, move, SKU and quantity");
            }
            this.orderLineId = orderLineId;
            this.moveId = moveId;
            this.skuCode = skuCode;
            this.quantity = quantity;
        }
    }
}
