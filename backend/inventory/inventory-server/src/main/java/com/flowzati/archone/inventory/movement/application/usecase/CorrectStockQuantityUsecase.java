package com.flowzati.archone.inventory.movement.application.usecase;

import com.flowzati.archone.foundation.error.StaleStateException;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.balance.domain.enums.StockRecordType;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockRecord;
import com.flowzati.archone.inventory.movement.application.enums.StockMovementErrorCode;
import com.flowzati.archone.inventory.movement.application.invocation.CorrectStockQuantityCommand;
import com.flowzati.archone.inventory.movement.application.service.StockCorrectionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CorrectStockQuantityUsecase {

    private final StockCorrectionService stockCorrectionService;

    public CorrectStockQuantityUsecase(StockCorrectionService stockCorrectionService) {
        this.stockCorrectionService = stockCorrectionService;
    }

    @Transactional
    public StockRecord correct(CorrectStockQuantityCommand command) {
        return stockCorrectionService
                .findCompleted(command.details(), StockRecordType.QUANTITY_CORRECTED, changes -> {
                    var change = changes.getFirst();
                    return change.onHandBefore() == command.expectedOnHandQuantity()
                            && change.onHandAfter() == command.actualOnHandQuantity();
                })
                .orElseGet(() -> change(command));
    }

    private StockRecord change(CorrectStockQuantityCommand command) {
        StockQuant quant = stockCorrectionService.lock(command.details());
        if (quant.getOnHandQuantity() != command.expectedOnHandQuantity()) {
            throw new StaleStateException(
                    StockMovementErrorCode.STOCK_CHANGED,
                    "On-hand quantity is now " + quant.getOnHandQuantity() + ", not "
                            + command.expectedOnHandQuantity());
        }
        return stockCorrectionService.changeQuantity(command.details(), quant, command.actualOnHandQuantity());
    }
}
