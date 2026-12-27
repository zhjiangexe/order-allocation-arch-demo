package com.flowzati.archone.inventory.location.application.usecase;

import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.inventory.location.application.enums.StockLocationErrorCode;
import com.flowzati.archone.inventory.location.application.store.StockLocationRecordStore;
import com.flowzati.archone.inventory.location.application.store.StockLocationStore;
import com.flowzati.archone.inventory.location.domain.valueobject.StockLocationRecord;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ListStockLocationRecordsUsecase {

    private final StockLocationStore stockLocationStore;
    private final StockLocationRecordStore stockLocationRecordStore;

    public ListStockLocationRecordsUsecase(
            StockLocationStore stockLocationStore, StockLocationRecordStore stockLocationRecordStore) {
        this.stockLocationStore = stockLocationStore;
        this.stockLocationRecordStore = stockLocationRecordStore;
    }

    public List<StockLocationRecord> listByLocation(UUID facilityId, UUID locationId) {
        return stockLocationStore
                .findById(locationId)
                .filter(location -> facilityId.equals(location.getFacilityId()))
                .map(location -> stockLocationRecordStore.findByLocation(location.getId()))
                .orElseThrow(() -> new NotFoundException(
                        StockLocationErrorCode.STOCK_LOCATION_NOT_FOUND, "Stock location not found: " + locationId));
    }
}
