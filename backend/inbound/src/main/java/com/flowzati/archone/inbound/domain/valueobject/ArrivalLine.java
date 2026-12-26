package com.flowzati.archone.inbound.domain.valueobject;

/** 一車裡一個商品的驗收結果；這車沒有的商品不會有這筆資料。 */
public record ArrivalLine(String skuCode, int acceptedQuantity, int damagedQuantity) {

    public ArrivalLine {
        if (skuCode == null || skuCode.isBlank()) {
            throw new IllegalArgumentException("Arrival line SKU is required");
        }
        if (acceptedQuantity < 0 || damagedQuantity < 0) {
            throw new IllegalArgumentException("Inspected quantities must not be negative");
        }
    }

    public ArrivalLine withAcceptedQuantity(int quantity) {
        return new ArrivalLine(skuCode, quantity, damagedQuantity);
    }
}
