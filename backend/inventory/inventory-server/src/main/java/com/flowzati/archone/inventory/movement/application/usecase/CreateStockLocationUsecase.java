package com.flowzati.archone.inventory.movement.application.usecase;

import com.flowzati.archone.foundation.error.AlreadyExistsException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.location.application.enums.StockLocationErrorCode;
import com.flowzati.archone.inventory.location.application.store.StockLocationRecordStore;
import com.flowzati.archone.inventory.location.application.store.StockLocationStore;
import com.flowzati.archone.inventory.location.domain.entity.StockLocation;
import com.flowzati.archone.inventory.location.domain.enums.LocationUsageType;
import com.flowzati.archone.inventory.location.domain.valueobject.StockLocationRecord;
import com.flowzati.archone.inventory.movement.application.invocation.CreateStockLocationCommand;
import com.flowzati.archone.inventory.movement.application.store.StockOperationTypeStore;
import com.flowzati.archone.inventory.movement.domain.entity.StockOperationType;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationDirection;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 新增倉庫的儲位。倉庫有第一個儲位時同時開通收貨與出貨，因此放在擁有作業類型的 movement。
 */
@Service
public class CreateStockLocationUsecase {

    private final StockLocationStore stockLocationStore;
    private final StockLocationRecordStore stockLocationRecordStore;
    private final StockOperationTypeStore stockOperationTypeStore;
    private final BusinessClock clock;

    public CreateStockLocationUsecase(
            StockLocationStore stockLocationStore,
            StockLocationRecordStore stockLocationRecordStore,
            StockOperationTypeStore stockOperationTypeStore,
            BusinessClock clock) {
        this.stockLocationStore = stockLocationStore;
        this.stockLocationRecordStore = stockLocationRecordStore;
        this.stockOperationTypeStore = stockOperationTypeStore;
        this.clock = clock;
    }

    @Transactional
    public StockLocation create(CreateStockLocationCommand command) {
        if (stockLocationStore.findByCode(command.facilityId(), command.code()).isPresent()) {
            throw new AlreadyExistsException(
                    StockLocationErrorCode.STOCK_LOCATION_CODE_EXISTS,
                    "Stock location code already exists: " + command.code());
        }
        StockLocation location =
                StockLocation.internal(IdGenerator.nextId(), command.facilityId(), command.code(), command.name());
        stockLocationStore.save(location);
        stockLocationRecordStore.save(new StockLocationRecord(
                location.getId(), null, location.codeAndName(), null, clock.instant(), command.userId()));
        openOperation(location, StockOperationDirection.INBOUND);
        openOperation(location, StockOperationDirection.OUTBOUND);
        return location;
    }

    private void openOperation(StockLocation location, StockOperationDirection direction) {
        if (stockOperationTypeStore.find(location.getFacilityId(), direction).isPresent()) {
            return;
        }
        boolean inbound = direction == StockOperationDirection.INBOUND;
        UUID partnerLocationId = stockLocationStore
                .findVirtual(inbound ? LocationUsageType.SUPPLIER : LocationUsageType.CUSTOMER)
                .map(StockLocation::getId)
                .orElseThrow(() -> new IllegalStateException("The partner location is not configured: " + direction));
        stockOperationTypeStore.save(new StockOperationType(
                IdGenerator.nextId(),
                location.getFacilityId(),
                direction,
                inbound ? "收貨" : "出貨",
                inbound ? partnerLocationId : location.getId(),
                inbound ? location.getId() : partnerLocationId));
    }
}
