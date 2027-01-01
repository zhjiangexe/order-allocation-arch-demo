package com.flowzati.archone.outbound.shipment.domain.valueobject;

import java.util.UUID;

/**
 * 一筆 Inventory movement 要出的數量；從哪個儲位拿由揀貨任務記錄。
 *
 * @param minRemainingDays 出貨時至少要剩幾天；沒有效期的商品為 {@code null}
 */
public record ShipmentLine(UUID orderLineId, UUID moveId, String skuCode, int quantity, Integer minRemainingDays) {

    public ShipmentLine {
        if (orderLineId == null || moveId == null) {
            throw new IllegalArgumentException("Shipment line requires order line and move IDs");
        }
        if (skuCode == null || skuCode.isBlank()) {
            throw new IllegalArgumentException("Shipment line SKU is required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Shipment line quantity must be positive");
        }
        if (minRemainingDays != null && minRemainingDays < 0) {
            throw new IllegalArgumentException("Minimum remaining days must not be negative");
        }
    }
}
