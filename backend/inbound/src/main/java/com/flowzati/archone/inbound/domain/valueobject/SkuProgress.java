package com.flowzati.archone.inbound.domain.valueobject;

/**
 * 一個商品到目前為止的進度，每個商品分開計算，不互相抵銷。
 *
 * <p>還差多少只看良品：不良品退回後補送的貨，不會因此變成超收。
 */
public record SkuProgress(
        String skuCode, int expectedQuantity, int acceptedQuantity, int damagedQuantity, int putawayQuantity) {

    public int outstandingQuantity() {
        return Math.max(expectedQuantity - acceptedQuantity, 0);
    }

    public int excessQuantity() {
        return Math.max(acceptedQuantity - expectedQuantity, 0);
    }
}
