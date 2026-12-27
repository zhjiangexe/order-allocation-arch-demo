package com.flowzati.archone.inventory.balance.application.usecase;

import com.flowzati.archone.inventory.balance.application.invocation.ListStockRecordsQuery;
import com.flowzati.archone.inventory.balance.application.store.StockRecordStore;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockRecord;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ListStockRecordsUsecase {

    private final StockRecordStore stockRecordStore;

    public ListStockRecordsUsecase(StockRecordStore stockRecordStore) {
        this.stockRecordStore = stockRecordStore;
    }

    public List<StockRecord> list(ListStockRecordsQuery query) {
        return stockRecordStore.findRecent(query.owners(), query.facilityId(), query.limit());
    }
}
