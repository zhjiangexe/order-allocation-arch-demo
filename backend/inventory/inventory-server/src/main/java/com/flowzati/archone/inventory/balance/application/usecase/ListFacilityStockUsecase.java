package com.flowzati.archone.inventory.balance.application.usecase;

import com.flowzati.archone.inventory.balance.application.result.StockQuantView;
import com.flowzati.archone.inventory.balance.application.store.StockQuantViewStore;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ListFacilityStockUsecase {

    private final StockQuantViewStore stockQuantViewStore;

    public ListFacilityStockUsecase(StockQuantViewStore stockQuantViewStore) {
        this.stockQuantViewStore = stockQuantViewStore;
    }

    /** 某貨主在一個倉庫所有儲位的批；排序、過期批與空結果的規則和查單一儲位相同。 */
    public List<StockQuantView> list(UUID ownerId, UUID facilityId) {
        return stockQuantViewStore.findBatchesInFacility(ownerId, facilityId);
    }
}
