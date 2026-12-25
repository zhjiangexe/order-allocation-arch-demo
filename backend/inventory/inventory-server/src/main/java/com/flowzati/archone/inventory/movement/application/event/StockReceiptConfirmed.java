package com.flowzati.archone.inventory.movement.application.event;

import java.time.Instant;
import java.util.UUID;

/**
 * 一筆收貨已加入庫存。
 *
 * <p>重送相同收貨時也會產生，{@code reportedAt} 是這次回報的時間，不是第一次加入庫存的時間。
 */
public record StockReceiptConfirmed(
        UUID receiptId, UUID ownerId, UUID facilityId, UUID locationId, String sku, int quantity, Instant reportedAt) {

    public StockReceiptConfirmed {
        if (receiptId == null) {
            throw new IllegalArgumentException("Receipt ID is required");
        }
        if (ownerId == null || facilityId == null || locationId == null) {
            throw new IllegalArgumentException("Stock receipt scope is required");
        }
        if (sku == null || sku.isBlank()) {
            throw new IllegalArgumentException("Stock receipt SKU is required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Stock receipt quantity must be positive");
        }
        if (reportedAt == null) {
            throw new IllegalArgumentException("Stock receipt report time is required");
        }
    }
}
