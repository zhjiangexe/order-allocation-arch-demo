package com.flowzati.archone.inventory.allocation.domain.valueobject;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Immutable eligible supply projected from one {@code StockQuant} row for pure allocation planning.
 *
 * @param expiryDate 沒有效期的商品是 {@code null}
 */
public record StockQuantSupply(
        UUID stockQuantId,
        UUID ownerId,
        UUID locationId,
        String skuCode,
        LocalDate inDate,
        LocalDate expiryDate,
        int availableToPromise) {

    public boolean isAcceptableFor(StockMoveDemand move) {
        return expiryDate == null || !expiryDate.isBefore(move.earliestExpiry());
    }

    public StockQuantSupply {
        if (stockQuantId == null
                || ownerId == null
                || locationId == null
                || skuCode == null
                || skuCode.isBlank()
                || inDate == null
                || availableToPromise <= 0) {
            throw new IllegalArgumentException("Stock quant supply is invalid or not allocatable");
        }
    }
}
