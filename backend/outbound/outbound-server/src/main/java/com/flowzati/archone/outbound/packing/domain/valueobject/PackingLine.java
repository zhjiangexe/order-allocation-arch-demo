package com.flowzati.archone.outbound.packing.domain.valueobject;

/** 一個商品要裝多少：開始包裝時揀到的數量。 */
public record PackingLine(String skuCode, int quantity) {
    public PackingLine {
        if (skuCode == null || skuCode.isBlank()) {
            throw new IllegalArgumentException("Packing line SKU is required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Packing line quantity must be positive");
        }
    }
}
