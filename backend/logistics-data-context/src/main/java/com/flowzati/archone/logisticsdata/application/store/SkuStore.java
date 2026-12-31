package com.flowzati.archone.logisticsdata.application.store;

import com.flowzati.archone.logisticsdata.domain.aggregate.Sku;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SkuStore {

    void save(Sku sku);

    Optional<Sku> findByCode(UUID ownerId, String skuCode);

    /** 鎖住到交易結束，避免兩個人同時修改時記錯改前的內容。 */
    Optional<Sku> findByCodeForUpdate(UUID ownerId, String skuCode);

    /** 列出某貨主某一款的所有規格，以規格編碼遞增排序。 */
    List<Sku> findByProduct(UUID ownerId, String productCode);

    /** 現場掃到這個值時會指到的規格：條碼或規格編碼等於它的都算。 */
    List<Sku> findByScannableCode(UUID ownerId, String code);
}
