package com.flowzati.archone.contracts.outbound.v1;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.flowzati.archone.messaging.events.IntegrationEvent;
import java.time.Instant;
import java.util.UUID;

/** 取消的訂單有一部分已揀的貨放回儲位，可以再答應給別的訂單；{@code putbackId} 相同就是同一筆，不得重複處理。 */
public final class PutbackConfirmedIntegrationEvent extends IntegrationEvent {

    public static final String EVENT_TYPE = "PutbackConfirmedIntegrationEvent";
    public static final int CONTRACT_VERSION = 1;

    private final UUID putbackId;
    private final UUID shipmentId;
    private final UUID stockOperationId;
    private final UUID orderId;
    private final UUID pickTaskId;
    /** 實際放回的儲位，可能不是原本拿貨的那一格。 */
    private final UUID locationId;

    private final int quantity;
    private final Instant putBackAt;
    /** 系統模擬或沒有登入功能的部署為 {@code null}。 */
    private final UUID putBackBy;

    @JsonCreator
    public PutbackConfirmedIntegrationEvent(
            @JsonProperty("eventId") UUID eventId,
            @JsonProperty("putbackId") UUID putbackId,
            @JsonProperty("shipmentId") UUID shipmentId,
            @JsonProperty("stockOperationId") UUID stockOperationId,
            @JsonProperty("orderId") UUID orderId,
            @JsonProperty("pickTaskId") UUID pickTaskId,
            @JsonProperty("locationId") UUID locationId,
            @JsonProperty("quantity") int quantity,
            @JsonProperty("putBackAt") Instant putBackAt,
            @JsonProperty("putBackBy") UUID putBackBy) {
        super(eventId);
        if (putbackId == null
                || shipmentId == null
                || stockOperationId == null
                || orderId == null
                || pickTaskId == null
                || locationId == null
                || putBackAt == null) {
            throw new IllegalArgumentException(
                    "Putback, shipment, stock operation, order, pick task, location and time are required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Putback quantity must be positive");
        }
        this.putbackId = putbackId;
        this.shipmentId = shipmentId;
        this.stockOperationId = stockOperationId;
        this.orderId = orderId;
        this.pickTaskId = pickTaskId;
        this.locationId = locationId;
        this.quantity = quantity;
        this.putBackAt = putBackAt;
        this.putBackBy = putBackBy;
    }

    public UUID getPutbackId() {
        return putbackId;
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

    public UUID getPickTaskId() {
        return pickTaskId;
    }

    public UUID getLocationId() {
        return locationId;
    }

    public int getQuantity() {
        return quantity;
    }

    public Instant getPutBackAt() {
        return putBackAt;
    }

    public UUID getPutBackBy() {
        return putBackBy;
    }

    @Override
    public String eventType() {
        return EVENT_TYPE;
    }
}
