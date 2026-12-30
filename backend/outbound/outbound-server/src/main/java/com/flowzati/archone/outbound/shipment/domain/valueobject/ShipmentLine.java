package com.flowzati.archone.outbound.shipment.domain.valueobject;

import java.util.UUID;

/** 一筆已指派的 Inventory movement 要從一個儲位取走的數量；分散在多個儲位時各一行。 */
public record ShipmentLine(UUID orderLineId, UUID moveId, String skuCode, UUID sourceLocationId, int quantity) {

    public ShipmentLine {
        if (orderLineId == null || moveId == null || sourceLocationId == null) {
            throw new IllegalArgumentException("Shipment line requires order line, move and location IDs");
        }
        if (skuCode == null || skuCode.isBlank()) {
            throw new IllegalArgumentException("Shipment line SKU is required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Shipment line quantity must be positive");
        }
    }
}
