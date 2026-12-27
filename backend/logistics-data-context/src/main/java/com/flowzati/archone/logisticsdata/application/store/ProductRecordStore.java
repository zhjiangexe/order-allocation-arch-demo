package com.flowzati.archone.logisticsdata.application.store;

import com.flowzati.archone.logisticsdata.domain.valueobject.ProductRecord;
import java.util.List;
import java.util.UUID;

public interface ProductRecordStore {

    /** 與新增或修改商品在同一個交易內呼叫。 */
    void save(UUID productId, ProductRecord productRecord);

    /** 由新到舊。 */
    List<ProductRecord> findByProduct(UUID productId);
}
