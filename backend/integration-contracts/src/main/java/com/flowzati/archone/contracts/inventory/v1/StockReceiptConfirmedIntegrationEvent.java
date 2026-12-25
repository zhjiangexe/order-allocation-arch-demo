package com.flowzati.archone.contracts.inventory.v1;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.flowzati.archone.messaging.events.IntegrationEvent;
import java.util.UUID;

/**
 * 一筆收貨已加入庫存。
 *
 * <p>重送相同收貨時會再發布一次，讓先前沒收到結果的一方仍能得知；接收端以 {@code receiptId} 判斷是否為同一筆，
 * 不得當成庫存又增加一次。
 */
public final class StockReceiptConfirmedIntegrationEvent extends IntegrationEvent {

    public static final String EVENT_TYPE = "StockReceiptConfirmedIntegrationEvent";
    public static final int CONTRACT_VERSION = 1;

    private final UUID receiptId;
    private final UUID ownerId;
    private final UUID facilityId;
    private final UUID locationId;
    private final String sku;
    private final int quantity;

    @JsonCreator
    public StockReceiptConfirmedIntegrationEvent(
            @JsonProperty("eventId") UUID eventId,
            @JsonProperty("receiptId") UUID receiptId,
            @JsonProperty("ownerId") UUID ownerId,
            @JsonProperty("facilityId") UUID facilityId,
            @JsonProperty("locationId") UUID locationId,
            @JsonProperty("sku") String sku,
            @JsonProperty("quantity") int quantity) {
        super(eventId);
        if (receiptId == null || ownerId == null || facilityId == null || locationId == null) {
            throw new IllegalArgumentException("Receipt, owner, facility and location IDs are required");
        }
        if (sku == null || sku.isBlank()) {
            throw new IllegalArgumentException("SKU is required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Received quantity must be positive");
        }
        this.receiptId = receiptId;
        this.ownerId = ownerId;
        this.facilityId = facilityId;
        this.locationId = locationId;
        this.sku = sku;
        this.quantity = quantity;
    }

    public UUID getReceiptId() {
        return receiptId;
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

    public int getQuantity() {
        return quantity;
    }

    @Override
    public String eventType() {
        return EVENT_TYPE;
    }
}
