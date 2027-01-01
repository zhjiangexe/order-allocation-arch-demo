package com.flowzati.archone.inventory.movement.application.usecase;

import com.flowzati.archone.inventory.movement.application.invocation.ListStockRecountsQuery;
import com.flowzati.archone.inventory.movement.application.result.StockRecountView;
import com.flowzati.archone.inventory.movement.application.store.StockRecountStore;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ListStockRecountsUsecase {

    private static final int RECENTLY_CLOSED = 20;

    private final StockRecountStore stockRecountStore;

    public ListStockRecountsUsecase(StockRecountStore stockRecountStore) {
        this.stockRecountStore = stockRecountStore;
    }

    @Transactional(readOnly = true)
    public List<StockRecountView> list(ListStockRecountsQuery query) {
        return stockRecountStore.findInFacility(query.owners(), query.facilityId(), RECENTLY_CLOSED);
    }
}
