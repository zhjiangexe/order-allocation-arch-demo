package com.flowzati.archone.contracts.inventory.v1;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.flowzati.archone.messaging.events.IntegrationEvent;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** 揀貨時缺的數量別格也沒有，要等補貨；補到後會再收到 {@link PickShortageReassignedIntegrationEvent}。 */
public final class PickShortageWaitingIntegrationEvent extends IntegrationEvent {
    public static final String EVENT_TYPE = "PickShortageWaitingIntegrationEvent";
    public static final int CONTRACT_VERSION = 1;

    private final UUID pickTaskId;
    private final UUID stockOperationId;
    private final UUID orderId;
    private final Instant reportedAt;

    @JsonCreator
    public PickShortageWaitingIntegrationEvent(
            @JsonProperty("eventId") UUID eventId,
            @JsonProperty("pickTaskId") UUID pickTaskId,
            @JsonProperty("stockOperationId") UUID stockOperationId,
            @JsonProperty("orderId") UUID orderId,
            @JsonProperty("reportedAt") Instant reportedAt) {
        super(eventId);
        this.pickTaskId = Objects.requireNonNull(pickTaskId, "Pick task ID is required");
        this.stockOperationId = Objects.requireNonNull(stockOperationId, "Stock operation ID is required");
        this.orderId = Objects.requireNonNull(orderId, "Order ID is required");
        this.reportedAt = Objects.requireNonNull(reportedAt, "Shortage time is required");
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

    public Instant getReportedAt() {
        return reportedAt;
    }

    @Override
    public String eventType() {
        return EVENT_TYPE;
    }
}
