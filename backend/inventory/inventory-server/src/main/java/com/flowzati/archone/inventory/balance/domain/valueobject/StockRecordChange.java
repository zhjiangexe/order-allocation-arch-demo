package com.flowzati.archone.inventory.balance.domain.valueobject;

import java.time.LocalDate;
import java.util.UUID;

/**
 * 一列庫存改前與改後的現有數量。
 *
 * @param expiryDate 沒有效期的商品是 {@code null}
 */
public record StockRecordChange(
        UUID stockQuantId,
        UUID locationId,
        String skuCode,
        LocalDate inDate,
        LocalDate expiryDate,
        int onHandBefore,
        int onHandAfter) {

    public StockRecordChange {
        if (stockQuantId == null || locationId == null || skuCode == null || inDate == null) {
            throw new IllegalArgumentException("A stock change must identify the stock quant");
        }
        if (onHandBefore < 0 || onHandAfter < 0 || onHandBefore == onHandAfter) {
            throw new IllegalArgumentException("A stock change must change a non-negative on-hand quantity");
        }
    }
}
