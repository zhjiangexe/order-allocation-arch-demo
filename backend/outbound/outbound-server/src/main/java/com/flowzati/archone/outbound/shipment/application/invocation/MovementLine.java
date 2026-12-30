package com.flowzati.archone.outbound.shipment.application.invocation;

import java.util.UUID;

/** {@link CreateShipmentCommand} 的一行：一筆已保留的 move 要出的數量。 */
public record MovementLine(UUID orderLineId, UUID moveId, String skuCode, int quantity) {

    public MovementLine {
        if (orderLineId == null || moveId == null) {
            throw new IllegalArgumentException("Movement line requires order line and move IDs");
        }
        if (skuCode == null || skuCode.isBlank() || quantity <= 0) {
            throw new IllegalArgumentException("Movement line requires SKU and positive quantity");
        }
    }
}
