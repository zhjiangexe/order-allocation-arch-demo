package com.flowzati.archone.inventory.allocation.domain.valueobject;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Immutable planning demand copied from one waiting or reserved {@code StockMove}.
 *
 * @param earliestExpiry 今天可以拿的最早效期；沒有效期的貨不受限制
 */
public record StockMoveDemand(
        UUID moveId, String sourceLineId, int lineSequence, String skuCode, int quantity, LocalDate earliestExpiry) {

    public StockMoveDemand {
        if (moveId == null
                || sourceLineId == null
                || sourceLineId.isBlank()
                || lineSequence <= 0
                || skuCode == null
                || skuCode.isBlank()
                || quantity <= 0
                || earliestExpiry == null) {
            throw new IllegalArgumentException("Stock move demand is invalid");
        }
    }
}
