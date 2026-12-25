package com.flowzati.archone.inventory.balance.domain.valueobject;

import java.util.UUID;

/**
 * 增加實體庫存的憑證。
 *
 * <p>{@code moveLineId} 讓每次增加都能回溯到搬運明細；balance 只保存識別碼，不依賴搬運的型別。
 */
public record StockIncrease(UUID moveLineId, UUID stockQuantId, int quantity) {

    public StockIncrease {
        if (moveLineId == null || stockQuantId == null) {
            throw new IllegalArgumentException("Stock increase requires a move line and a stock quant");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Stock increase quantity must be positive");
        }
    }
}
