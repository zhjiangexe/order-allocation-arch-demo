package com.flowzati.archone.contracts.outbound.v1;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.flowzati.archone.messaging.events.IntegrationEvent;
import java.time.Instant;
import java.util.UUID;

/**
 * 取消的訂單有已揀的貨找不到，或放不回儲位；{@code reportId} 相同就是同一筆，不得重複處理。
 *
 * <p>一定在同一張單的 {@link ShipmentCancelledIntegrationEvent} 之後。
 */
public final class UnreturnedGoodsReportedIntegrationEvent extends IntegrationEvent {

    public static final String EVENT_TYPE = "UnreturnedGoodsReportedIntegrationEvent";
    public static final int CONTRACT_VERSION = 1;

    private final UUID reportId;
    private final UUID shipmentId;
    private final UUID stockOperationId;
    private final UUID orderId;
    private final UUID pickTaskId;
    private final int quantity;
    private final String reason;
    private final Instant reportedAt;
    /** 沒有登入功能的部署為 {@code null}。 */
    private final UUID reportedBy;

    @JsonCreator
    public UnreturnedGoodsReportedIntegrationEvent(
            @JsonProperty("eventId") UUID eventId,
            @JsonProperty("reportId") UUID reportId,
            @JsonProperty("shipmentId") UUID shipmentId,
            @JsonProperty("stockOperationId") UUID stockOperationId,
            @JsonProperty("orderId") UUID orderId,
            @JsonProperty("pickTaskId") UUID pickTaskId,
            @JsonProperty("quantity") int quantity,
            @JsonProperty("reason") String reason,
            @JsonProperty("reportedAt") Instant reportedAt,
            @JsonProperty("reportedBy") UUID reportedBy) {
        super(eventId);
        if (reportId == null
                || shipmentId == null
                || stockOperationId == null
                || orderId == null
                || pickTaskId == null
                || reportedAt == null) {
            throw new IllegalArgumentException(
                    "Report, shipment, stock operation, order, pick task and time are required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Unreturned quantity must be positive");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("State why the goods were not returned");
        }
        this.reportId = reportId;
        this.shipmentId = shipmentId;
        this.stockOperationId = stockOperationId;
        this.orderId = orderId;
        this.pickTaskId = pickTaskId;
        this.quantity = quantity;
        this.reason = reason;
        this.reportedAt = reportedAt;
        this.reportedBy = reportedBy;
    }

    public UUID getReportId() {
        return reportId;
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

    public int getQuantity() {
        return quantity;
    }

    public String getReason() {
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
