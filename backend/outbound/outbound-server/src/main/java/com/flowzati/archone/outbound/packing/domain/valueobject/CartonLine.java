package com.flowzati.archone.outbound.packing.domain.valueobject;

/** 一個箱子裡的一個商品與數量。 */
public record CartonLine(String skuCode, int quantity) {
    public CartonLine {
        if (skuCode == null || skuCode.isBlank()) {
            throw new IllegalArgumentException("Carton line SKU is required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Carton line quantity must be positive");
        }
    }
}
