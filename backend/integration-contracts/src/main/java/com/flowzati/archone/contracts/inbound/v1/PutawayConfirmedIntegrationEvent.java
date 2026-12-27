package com.flowzati.archone.contracts.inbound.v1;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.flowzati.archone.messaging.events.IntegrationEvent;
import java.time.LocalDate;
import java.util.UUID;

/**
 * 一批貨已放進儲位，等待加入庫存。
 *
 * <p>庫存尚未增加時會再發布一次；接收端以 {@code putawayId} 判斷是否為同一筆，不得重複增加庫存。
 */
public final class PutawayConfirmedIntegrationEvent extends IntegrationEvent {

    public static final String EVENT_TYPE = "PutawayConfirmedIntegrationEvent";
    public static final int CONTRACT_VERSION = 1;

    private final UUID putawayId;
    private final UUID inboundOrderId;
    private final UUID ownerId;
    private final UUID facilityId;
    private final UUID locationId;
    private final String sku;
    private final LocalDate inDate;
    private final LocalDate expiryDate;
    private final int quantity;
    /** 沒有登入功能的部署為 {@code null}。 */
    private final UUID putAwayBy;

    @JsonCreator
    public PutawayConfirmedIntegrationEvent(
            @JsonProperty("eventId") UUID eventId,
            @JsonProperty("putawayId") UUID putawayId,
            @JsonProperty("inboundOrderId") UUID inboundOrderId,
            @JsonProperty("ownerId") UUID ownerId,
            @JsonProperty("facilityId") UUID facilityId,
            @JsonProperty("locationId") UUID locationId,
            @JsonProperty("sku") String sku,
            @JsonProperty("inDate") LocalDate inDate,
            @JsonProperty("expiryDate") LocalDate expiryDate,
            @JsonProperty("quantity") int quantity,
            @JsonProperty("putAwayBy") UUID putAwayBy) {
        super(eventId);
        if (putawayId == null
                || inboundOrderId == null
                || ownerId == null
                || facilityId == null
                || locationId == null) {
            throw new IllegalArgumentException("Putaway, inbound order, owner, facility and location IDs are required");
        }
        if (sku == null || sku.isBlank()) {
            throw new IllegalArgumentException("SKU is required");
        }
        if (inDate == null || expiryDate == null) {
            throw new IllegalArgumentException("In-date and expiry date are required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Putaway quantity must be positive");
        }
        this.putawayId = putawayId;
        this.inboundOrderId = inboundOrderId;
        this.ownerId = ownerId;
        this.facilityId = facilityId;
        this.locationId = locationId;
        this.sku = sku;
        this.inDate = inDate;
        this.expiryDate = expiryDate;
        this.quantity = quantity;
        this.putAwayBy = putAwayBy;
    }

    public UUID getPutawayId() {
        return putawayId;
    }

    public UUID getInboundOrderId() {
        return inboundOrderId;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public UUID getFacilityId() {
        return facilityId;
    }

    public UUID getLocationId() {
        return locationId;
    }

    public String getSku() {
        return sku;
    }

    public LocalDate getInDate() {
        return inDate;
    }

    public LocalDate getExpiryDate() {
        return expiryDate;
    }

    public int getQuantity() {
        return quantity;
    }

    public UUID getPutAwayBy() {
        return putAwayBy;
    }

    @Override
    public String eventType() {
        return EVENT_TYPE;
    }
}
