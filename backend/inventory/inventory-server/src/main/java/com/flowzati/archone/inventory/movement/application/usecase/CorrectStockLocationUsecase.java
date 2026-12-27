package com.flowzati.archone.inventory.movement.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationRuleViolationException;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.balance.domain.enums.StockRecordType;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockRecord;
import com.flowzati.archone.inventory.location.domain.entity.StockLocation;
import com.flowzati.archone.inventory.movement.application.enums.StockMovementErrorCode;
import com.flowzati.archone.inventory.movement.application.invocation.CorrectStockLocationCommand;
import com.flowzati.archone.inventory.movement.application.service.StockCorrectionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CorrectStockLocationUsecase {

    private final StockCorrectionService stockCorrectionService;

    public CorrectStockLocationUsecase(StockCorrectionService stockCorrectionService) {
        this.stockCorrectionService = stockCorrectionService;
    }

    @Transactional
    public StockRecord correct(CorrectStockLocationCommand command) {
        return stockCorrectionService
                .findCompleted(command.details(), StockRecordType.LOCATION_CORRECTED, changes -> {
                    var target = changes.getLast();
                    return target.locationId().equals(command.actualLocationId())
                            && target.onHandAfter() - target.onHandBefore() == command.quantity();
                })
                .orElseGet(() -> move(command));
    }

    private StockRecord move(CorrectStockLocationCommand command) {
        StockQuant quant = stockCorrectionService.find(command.details());
        if (quant.getLocationId().equals(command.actualLocationId())) {
            throw new IllegalArgumentException("The corrected location must be different");
        }
        StockLocation recorded = stockCorrectionService.internalLocation(quant.getLocationId());
        StockLocation actual = stockCorrectionService.internalLocation(command.actualLocationId());
        if (!recorded.getFacilityId().equals(actual.getFacilityId())) {
            throw new ApplicationRuleViolationException(
                    StockMovementErrorCode.STOCK_LOCATION_IN_ANOTHER_FACILITY,
                    "Stock location " + actual.getId() + " belongs to another facility");
        }
        return stockCorrectionService.moveToBatch(
                command.details(),
                StockRecordType.LOCATION_CORRECTED,
                command.quantity(),
                actual.getId(),
                quant.getExpiryDate());
    }
}
