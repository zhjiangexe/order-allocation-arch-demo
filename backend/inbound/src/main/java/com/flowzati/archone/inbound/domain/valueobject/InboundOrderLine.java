package com.flowzati.archone.inbound.domain.valueobject;

/** 貨主預告的一個商品；到倉後不再改變，實收另外記在每一車。 */
public record InboundOrderLine(String skuCode, int expectedQuantity) {

    public InboundOrderLine {
        if (skuCode == null || skuCode.isBlank()) {
            throw new IllegalArgumentException("Inbound order line SKU is required");
        }
        if (expectedQuantity <= 0) {
            throw new IllegalArgumentException("Expected quantity must be positive");
        }
    }
}
