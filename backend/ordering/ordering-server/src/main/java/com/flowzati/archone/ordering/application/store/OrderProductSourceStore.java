package com.flowzati.archone.ordering.application.store;

import com.flowzati.archone.ordering.application.result.OrderProductSource;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Logistics data 提供給 Ordering 的唯讀來源：收單時要固定下來的商品設定。 */
public interface OrderProductSourceStore {

    /** 以規格編碼為鍵；這個貨主沒有的規格不會出現。 */
    Map<String, OrderProductSource> findBySkuCode(UUID ownerId, Collection<String> skuCodes);
}
