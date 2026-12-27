package com.flowzati.archone.logisticsdata.application.store;

import com.flowzati.archone.logisticsdata.domain.aggregate.Product;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductStore {

    void save(Product product);

    Optional<Product> findByCode(UUID ownerId, String productCode);

    /** 鎖住到交易結束，避免兩個人同時修改時記錯改前的內容。 */
    Optional<Product> findByCodeForUpdate(UUID ownerId, String productCode);

    /**
     * 列出某貨主的所有款，以款號遞增排序。
     *
     * <p>沒有「列出所有款」的查詢：款號由貨主自訂且跨貨主撞號，不帶貨主的清單無法解讀。
     */
    List<Product> findByOwner(UUID ownerId);
}
