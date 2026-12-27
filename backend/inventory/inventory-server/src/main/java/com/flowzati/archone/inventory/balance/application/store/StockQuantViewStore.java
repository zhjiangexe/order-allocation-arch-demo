package com.flowzati.archone.inventory.balance.application.store;

import com.flowzati.archone.inventory.balance.application.result.StockQuantView;
import java.util.List;
import java.util.UUID;

/** Focused Store for the operator-facing stock-by-location projection. */
public interface StockQuantViewStore {

    /** Returns an immutable list ordered by SKU, expiry date, in-date and stock-quant identity. */
    List<StockQuantView> findBatchesInLocation(UUID ownerId, UUID locationId);

    /** 這個倉庫所有儲位上的批，排序與單一儲位相同。 */
    List<StockQuantView> findBatchesInFacility(UUID ownerId, UUID facilityId);
}
