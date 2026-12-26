package com.flowzati.archone.orchestration.contract.workflow.inbound.invocation;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/** 已放進儲位、等待加進庫存的一批貨。 */
public record PutawayStockUpdateInput(
        UUID putawayId,
        UUID ownerId,
        UUID facilityId,
        UUID locationId,
        String sku,
        LocalDate inDate,
        LocalDate expiryDate,
        int quantity) {

    public PutawayStockUpdateInput {
        Objects.requireNonNull(putawayId, "Putaway ID is required");
        Objects.requireNonNull(ownerId, "Owner ID is required");
        Objects.requireNonNull(facilityId, "Facility ID is required");
        Objects.requireNonNull(locationId, "Location ID is required");
        if (sku == null || sku.isBlank()) {
            throw new IllegalArgumentException("SKU is required");
        }
        Objects.requireNonNull(inDate, "In-date is required");
        Objects.requireNonNull(expiryDate, "Expiry date is required");
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }
    }
}
