package com.flowzati.archone.inventory.allocation.application.result;

import java.time.LocalDate;
import java.util.UUID;

/**
 * One committed move-to-quant quantity and the location it has to be picked from.
 *
 * @param expiryDate 這批的效期；沒有效期的商品為 {@code null}
 * @param mixedExpiry 這個儲位同一個貨主同一個商品還有別的效期的貨，拿的時候要分辨
 */
public record AssignedMoveLine(
        UUID stockQuantId, UUID locationId, int quantity, LocalDate expiryDate, boolean mixedExpiry) {

    public AssignedMoveLine {
        if (stockQuantId == null || locationId == null || quantity <= 0) {
            throw new IllegalArgumentException(
                    "Assigned move line requires stock quant, location and positive quantity");
        }
    }

    /** 沒有效期的一批。 */
    public AssignedMoveLine(UUID stockQuantId, UUID locationId, int quantity) {
        this(stockQuantId, locationId, quantity, null, false);
    }
}
