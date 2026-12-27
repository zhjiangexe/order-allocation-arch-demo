package com.flowzati.archone.orchestration.contract.activity.inventory;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * 要求 Inventory 增加庫存；{@code receiptId} 相同時只增加一次。
 *
 * @param inboundOrderId 由哪張入庫單上架，供庫存異動紀錄使用
 * @param putAwayBy 上架的人；沒有登入功能的部署為 {@code null}
 */
public record ConfirmStockReceiptActivityInput(
        UUID receiptId,
        UUID ownerId,
        UUID facilityId,
        UUID locationId,
        String sku,
        LocalDate inDate,
        LocalDate expiryDate,
        int quantity,
        UUID inboundOrderId,
        UUID putAwayBy) {

    public ConfirmStockReceiptActivityInput {
        Objects.requireNonNull(receiptId, "Receipt ID is required");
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
