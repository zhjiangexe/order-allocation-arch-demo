package com.flowzati.archone.inventory.movement.application.usecase;

import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.balance.domain.enums.StockRecordType;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockRecord;
import com.flowzati.archone.inventory.movement.application.invocation.CorrectStockExpiryCommand;
import com.flowzati.archone.inventory.movement.application.service.StockCorrectionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CorrectStockExpiryUsecase {

    private final StockCorrectionService stockCorrectionService;

    public CorrectStockExpiryUsecase(StockCorrectionService stockCorrectionService) {
        this.stockCorrectionService = stockCorrectionService;
    }

    @Transactional
    public StockRecord correct(CorrectStockExpiryCommand command) {
        return stockCorrectionService
                .findCompleted(command.details(), StockRecordType.EXPIRY_CORRECTED, changes -> {
                    var target = changes.getLast();
                    return command.actualExpiryDate().equals(target.expiryDate())
                            && target.onHandAfter() - target.onHandBefore() == command.quantity();
                })
                .orElseGet(() -> move(command));
    }

    private StockRecord move(CorrectStockExpiryCommand command) {
        StockQuant quant = stockCorrectionService.find(command.details());
        if (quant.getExpiryDate() == null) {
            throw new IllegalArgumentException("The product has no expiry date to correct");
        }
        if (quant.getExpiryDate().equals(command.actualExpiryDate())) {
            throw new IllegalArgumentException("The corrected expiry date must be different");
        }
        return stockCorrectionService.moveToBatch(
                command.details(),
                StockRecordType.EXPIRY_CORRECTED,
                command.quantity(),
                quant.getLocationId(),
                command.actualExpiryDate());
    }
}
