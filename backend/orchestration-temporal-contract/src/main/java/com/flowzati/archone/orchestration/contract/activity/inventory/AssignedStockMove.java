package com.flowzati.archone.orchestration.contract.activity.inventory;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * The quantity one assigned Inventory movement takes from one location and one expiry date, needed by Outbound
 * execution.
 *
 * @param expiryDate 要拿的效期；沒有效期的商品為 {@code null}。揀貨帶上效期之前記下的結果沒有這一項
 * @param mixedExpiry 這個儲位同一個商品還有別的效期，拿的時候要分辨。揀貨帶上效期之前記下的結果沒有這一項，視為
 *     {@code false}
 */
public record AssignedStockMove(
        UUID orderLineId,
        UUID moveId,
        String skuCode,
        UUID sourceLocationId,
        int quantity,
        LocalDate expiryDate,
        boolean mixedExpiry) {

    public AssignedStockMove {
        Objects.requireNonNull(orderLineId, "Order line ID is required");
        Objects.requireNonNull(moveId, "Move ID is required");
        Objects.requireNonNull(sourceLocationId, "Source location ID is required");
        if (skuCode == null || skuCode.isBlank() || quantity <= 0) {
            throw new IllegalArgumentException("Assigned movement requires SKU and positive quantity");
        }
    }

    /** 沒有效期的一筆。 */
    public AssignedStockMove(UUID orderLineId, UUID moveId, String skuCode, UUID sourceLocationId, int quantity) {
        this(orderLineId, moveId, skuCode, sourceLocationId, quantity, null, false);
    }

    /** 同一筆搬運在同一個儲位、同一個效期的另一批，數量合在一起。 */
    public AssignedStockMove plus(AssignedStockMove other) {
        return new AssignedStockMove(
                orderLineId,
                moveId,
                skuCode,
                sourceLocationId,
                Math.addExact(quantity, other.quantity),
                expiryDate,
                mixedExpiry || other.mixedExpiry);
    }
}
