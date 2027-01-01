package com.flowzati.archone.contracts.outbound.v1;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.flowzati.archone.messaging.events.IntegrationEvent;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** 揀貨的人在一格拿不到要拿的數量；{@code pickTaskId} 相同就是同一次回報，不得重複處理。 */
public final class PickShortageReportedIntegrationEvent extends IntegrationEvent {
    public static final String EVENT_TYPE = "PickShortageReportedIntegrationEvent";
    public static final int CONTRACT_VERSION = 1;

    /** 儲位上找不到，或找到了但壞掉不能出。 */
    public enum Reason {
        NOT_FOUND,
        DAMAGED
    }

    private final UUID pickTaskId;
    private final UUID shipmentId;
    private final UUID stockOperationId;
    private final UUID orderId;
    private final UUID stockMoveId;
    private final UUID sourceLocationId;
    /** 原本要拿的效期；沒有效期的商品為 {@code null}。 */
    private final LocalDate expiryDate;
    /** 缺幾件，不含已經拿到的。 */
    private final int shortQuantity;

    private final Reason reason;
    private final Instant reportedAt;
    /** 沒有登入功能的部署為 {@code null}。 */
    private final UUID reportedBy;

    @JsonCreator
    public PickShortageReportedIntegrationEvent(
            @JsonProperty("eventId") UUID eventId,
            @JsonProperty("pickTaskId") UUID pickTaskId,
            @JsonProperty("shipmentId") UUID shipmentId,
            @JsonProperty("stockOperationId") UUID stockOperationId,
            @JsonProperty("orderId") UUID orderId,
            @JsonProperty("stockMoveId") UUID stockMoveId,
            @JsonProperty("sourceLocationId") UUID sourceLocationId,
            @JsonProperty("expiryDate") LocalDate expiryDate,
            @JsonProperty("shortQuantity") int shortQuantity,
            @JsonProperty("reason") Reason reason,
            @JsonProperty("reportedAt") Instant reportedAt,
            @JsonProperty("reportedBy") UUID reportedBy) {
        super(eventId);
        if (pickTaskId == null
                || shipmentId == null
                || stockOperationId == null
                || orderId == null
                || stockMoveId == null
                || sourceLocationId == null
                || reason == null
                || reportedAt == null) {
            throw new IllegalArgumentException(
                    "Pick task, shipment, stock operation, order, move, location, reason and time are required");
        }
        if (shortQuantity <= 0) {
            throw new IllegalArgumentException("Short quantity must be positive");
        }
        this.pickTaskId = pickTaskId;
        this.shipmentId = shipmentId;
        this.stockOperationId = stockOperationId;
        this.orderId = orderId;
        this.stockMoveId = stockMoveId;
        this.sourceLocationId = sourceLocationId;
        this.expiryDate = expiryDate;
        this.shortQuantity = shortQuantity;
        this.reason = reason;
        this.reportedAt = reportedAt;
        this.reportedBy = reportedBy;
    }

    public UUID getPickTaskId() {
        return pickTaskId;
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

    public UUID getStockMoveId() {
        return stockMoveId;
    }

    public UUID getSourceLocationId() {
        return sourceLocationId;
    }

    public LocalDate getExpiryDate() {
        return expiryDate;
    }

    public int getShortQuantity() {
        return shortQuantity;
    }

    public Reason getReason() {
        return reason;
    }

    public Instant getReportedAt() {
        return reportedAt;
    }

    public UUID getReportedBy() {
        return reportedBy;
    }

    @Override
    public String eventType() {
        return EVENT_TYPE;
    }
}
