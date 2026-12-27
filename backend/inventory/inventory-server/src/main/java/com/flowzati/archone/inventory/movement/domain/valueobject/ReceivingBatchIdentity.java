package com.flowzati.archone.inventory.movement.domain.valueobject;

import java.time.LocalDate;

/**
 * 入庫日與效期共同參與 StockQuant 的批次身分。
 *
 * @param expiryDate 沒有效期的商品是 {@code null}
 */
public record ReceivingBatchIdentity(LocalDate inDate, LocalDate expiryDate) {

    public ReceivingBatchIdentity {
        if (inDate == null) {
            throw new IllegalArgumentException("A batch is identified by its arrival");
        }
    }
}
