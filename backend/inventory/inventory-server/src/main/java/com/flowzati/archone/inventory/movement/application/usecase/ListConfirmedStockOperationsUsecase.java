package com.flowzati.archone.inventory.movement.application.usecase;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.inventory.movement.application.result.StockOperationView;
import com.flowzati.archone.inventory.movement.application.store.StockOperationViewStore;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 列出等待配貨（CONFIRMED）的出庫作業。 */
@Service
@Transactional(readOnly = true)
public class ListConfirmedStockOperationsUsecase {

    private final StockOperationViewStore stockOperationViewStore;

    public ListConfirmedStockOperationsUsecase(StockOperationViewStore stockOperationViewStore) {
        this.stockOperationViewStore = stockOperationViewStore;
    }

    public List<StockOperationView> list(AccessibleOwners owners, int limit) {
        return owners.unrestricted()
                ? stockOperationViewStore.findConfirmedOutbound(limit)
                : stockOperationViewStore.findConfirmedOutbound(owners.ownerIds(), limit);
    }
}
