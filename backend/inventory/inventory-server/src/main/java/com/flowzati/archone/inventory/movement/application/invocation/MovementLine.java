package com.flowzati.archone.inventory.movement.application.invocation;

/**
 * One source line normalized for Stock Operation registration.
 *
 * @param minRemainingDays 出貨時至少還要剩幾天才到期；沒有效期的商品為 {@code null}
 */
public record MovementLine(String sourceLineId, String skuCode, int quantity, Integer minRemainingDays) {

    public MovementLine {
        if (sourceLineId == null || sourceLineId.isBlank()) {
            throw new IllegalArgumentException("Source line ID is required");
        }
        if (skuCode == null || skuCode.isBlank()) {
            throw new IllegalArgumentException("SKU code is required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Movement quantity must be positive");
        }
        if (minRemainingDays != null && minRemainingDays < 0) {
            throw new IllegalArgumentException("Minimum remaining days cannot be negative");
        }
    }
}
