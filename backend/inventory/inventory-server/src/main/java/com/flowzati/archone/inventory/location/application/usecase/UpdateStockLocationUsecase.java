package com.flowzati.archone.inventory.location.application.usecase;

import com.flowzati.archone.foundation.error.AlreadyExistsException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.location.application.enums.StockLocationErrorCode;
import com.flowzati.archone.inventory.location.application.invocation.UpdateStockLocationCommand;
import com.flowzati.archone.inventory.location.application.store.StockLocationRecordStore;
import com.flowzati.archone.inventory.location.application.store.StockLocationStore;
import com.flowzati.archone.inventory.location.domain.entity.StockLocation;
import com.flowzati.archone.inventory.location.domain.valueobject.StockLocationRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UpdateStockLocationUsecase {

    private final StockLocationStore stockLocationStore;
    private final StockLocationRecordStore stockLocationRecordStore;
    private final BusinessClock clock;

    public UpdateStockLocationUsecase(
            StockLocationStore stockLocationStore,
            StockLocationRecordStore stockLocationRecordStore,
            BusinessClock clock) {
        this.stockLocationStore = stockLocationStore;
        this.stockLocationRecordStore = stockLocationRecordStore;
        this.clock = clock;
    }

    /** 內容都沒有改變時不新增紀錄。 */
    @Transactional
    public StockLocation update(UpdateStockLocationCommand command) {
        StockLocation before = stockLocationStore
                .findByIdForUpdate(command.locationId())
                .filter(location -> command.facilityId().equals(location.getFacilityId()))
                .orElseThrow(() -> new NotFoundException(
                        StockLocationErrorCode.STOCK_LOCATION_NOT_FOUND,
                        "Stock location not found: " + command.locationId()));
        StockLocation after =
                StockLocation.internal(before.getId(), before.getFacilityId(), command.code(), command.name());
        if (after.codeAndName().equals(before.codeAndName())) {
            return before;
        }
        stockLocationStore
                .findByCode(before.getFacilityId(), command.code())
                .filter(other -> !other.getId().equals(before.getId()))
                .ifPresent(other -> {
                    throw new AlreadyExistsException(
                            StockLocationErrorCode.STOCK_LOCATION_CODE_EXISTS,
                            "Stock location code already exists: " + command.code());
                });
        stockLocationStore.save(after);
        stockLocationRecordStore.save(new StockLocationRecord(
                after.getId(),
                before.codeAndName(),
                after.codeAndName(),
                command.reason(),
                clock.instant(),
                command.userId()));
        return after;
    }
}
