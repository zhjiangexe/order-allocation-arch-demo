package com.flowzati.archone.contracts.outbound.v1;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.flowzati.archone.messaging.events.IntegrationEvent;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 出貨單取消完成：現場已停下，揀走的貨也找到了。
 *
 * <p>還沒揀的數量可以立刻空出來；{@code pickedGoods} 是已經離開儲位的貨，放回儲位（{@link PutbackConfirmedIntegrationEvent}）
 * 之前不能再答應給別的訂單。
 */
public final class ShipmentCancelledIntegrationEvent extends IntegrationEvent {

    public static final String EVENT_TYPE = "ShipmentCancelledIntegrationEvent";
    public static final int CONTRACT_VERSION = 1;

    private final UUID shipmentId;
    private final UUID stockOperationId;
    private final UUID orderId;
    private final UUID cancellationRequestId;
    private final Instant cancellationRequestedAt;
    private final String cancellationReason;
    private final Instant cancelledAt;
    private final List<PickedGoods> pickedGoods;

    @JsonCreator
    public ShipmentCancelledIntegrationEvent(
            @JsonProperty("eventId") UUID eventId,
            @JsonProperty("shipmentId") UUID shipmentId,
            @JsonProperty("stockOperationId") UUID stockOperationId,
            @JsonProperty("orderId") UUID orderId,
            @JsonProperty("cancellationRequestId") UUID cancellationRequestId,
            @JsonProperty("cancellationRequestedAt") Instant cancellationRequestedAt,
            @JsonProperty("cancellationReason") String cancellationReason,
            @JsonProperty("cancelledAt") Instant cancelledAt,
            @JsonProperty("pickedGoods") List<PickedGoods> pickedGoods) {
        super(eventId);
        this.shipmentId = Objects.requireNonNull(shipmentId, "Shipment ID is required");
        this.stockOperationId = Objects.requireNonNull(stockOperationId, "Stock operation ID is required");
        this.orderId = Objects.requireNonNull(orderId, "Order ID is required");
        this.cancellationRequestId =
                Objects.requireNonNull(cancellationRequestId, "Cancellation request ID is required");
        this.cancellationRequestedAt =
                Objects.requireNonNull(cancellationRequestedAt, "Cancellation request time is required");
        if (cancellationReason == null || cancellationReason.isBlank()) {
            throw new IllegalArgumentException("Cancellation reason is required");
        }
        if (cancellationReason.length() > 512) {
            throw new IllegalArgumentException("Cancellation reason must not exceed 512 characters");
        }
        this.cancellationReason = cancellationReason;
        this.cancelledAt = Objects.requireNonNull(cancelledAt, "Cancellation completion time is required");
        this.pickedGoods = List.copyOf(Objects.requireNonNull(pickedGoods, "Picked goods are required"));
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

    public UUID getCancellationRequestId() {
        return cancellationRequestId;
    }

    public Instant getCancellationRequestedAt() {
        return cancellationRequestedAt;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    /** 取消時已經從儲位拿走的貨；一筆都沒拿時是空的。 */
    public List<PickedGoods> getPickedGoods() {
        return pickedGoods;
    }

    @Override
    public String eventType() {
        return EVENT_TYPE;
    }

    /**
     * @param stockMoveId 這筆揀貨屬於哪一段搬運
     * @param expiryDate 沒有效期的商品為 {@code null}
     */
    public record PickedGoods(
            UUID pickTaskId, UUID stockMoveId, UUID sourceLocationId, LocalDate expiryDate, int quantity) {

        public PickedGoods {
            if (pickTaskId == null || stockMoveId == null || sourceLocationId == null || quantity <= 0) {
                throw new IllegalArgumentException(
                        "Picked goods require pick task, stock move, source location and a positive quantity");
            }
        }
    }
}
