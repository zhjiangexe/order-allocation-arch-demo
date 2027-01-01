package com.flowzati.archone.inventory.balance.application.store;

import java.time.Instant;
import java.util.UUID;

/** 等複查的儲位：還沒複查完之前，那一格的那個商品不能配給任何訂單。 */
public interface StockRecountStore {

    /**
     * 要求複查一格裡的一個商品；已經在等複查時沿用同一筆。呼叫端必須先鎖住這個商品的庫存。
     *
     * @return 複查的識別碼
     */
    UUID openIfAbsent(UUID ownerId, UUID locationId, String skuCode, Instant openedAt);
}
