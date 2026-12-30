package com.flowzati.archone.inventory.movement.application.usecase;

import com.flowzati.archone.inventory.movement.application.result.StockOperationRecordView;
import com.flowzati.archone.inventory.movement.application.store.StockOperationRecordStore;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationSource;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 一張訂單的庫存作業操作紀錄，依發生順序。 */
@Service
public class ListPrimaryOrderStockOperationRecordsUsecase {

    private final StockOperationRecordStore stockOperationRecordStore;

    public ListPrimaryOrderStockOperationRecordsUsecase(StockOperationRecordStore stockOperationRecordStore) {
        this.stockOperationRecordStore = stockOperationRecordStore;
    }

    @Transactional(readOnly = true)
    public List<StockOperationRecordView> list(UUID orderId) {
        return stockOperationRecordStore.findBySource(StockOperationSource.primaryOrder(orderId.toString()));
    }
}
