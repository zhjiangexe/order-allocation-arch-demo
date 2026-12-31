package com.flowzati.archone.inventory.allocation.application.store;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/** 找出哪些批次所在的儲位，同一個貨主同一個商品還放著別的效期的貨。 */
public interface MixedExpiryLocationStore {

    /** 只算還有在手量的貨；不在結果裡的批次，所在的儲位只有它這一種效期。 */
    Set<UUID> findStockQuantsStoredWithAnotherExpiry(Collection<UUID> stockQuantIds);
}
