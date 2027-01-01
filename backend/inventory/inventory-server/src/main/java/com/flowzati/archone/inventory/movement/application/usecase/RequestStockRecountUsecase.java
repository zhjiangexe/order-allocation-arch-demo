package com.flowzati.archone.inventory.movement.application.usecase;

import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.inventory.balance.application.store.StockQuantStore;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.movement.application.enums.StockMovementErrorCode;
import com.flowzati.archone.inventory.movement.application.invocation.RequestStockRecountCommand;
import com.flowzati.archone.inventory.movement.application.store.CommittableStockStore;
import com.flowzati.archone.inventory.movement.application.store.StockRecountStore;
import com.flowzati.archone.inventory.movement.domain.enums.RecountCause;
import com.flowzati.archone.inventory.movement.domain.valueobject.RecountReport;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 發現數量和帳上不同：那一格的那個商品先停用，等人複查。 */
@Service
public class RequestStockRecountUsecase {

    private final StockQuantStore stockQuantStore;
    private final CommittableStockStore committableStockStore;
    private final StockRecountStore stockRecountStore;

    public RequestStockRecountUsecase(
            StockQuantStore stockQuantStore,
            CommittableStockStore committableStockStore,
            StockRecountStore stockRecountStore) {
        this.stockQuantStore = stockQuantStore;
        this.committableStockStore = committableStockStore;
        this.stockRecountStore = stockRecountStore;
    }

    @Transactional
    public void request(RequestStockRecountCommand command) {
        StockQuant quant = stockQuantStore
                .findById(command.stockQuantId())
                .filter(found -> command.owners().includes(found.getOwnerId()))
                .orElseThrow(() -> new NotFoundException(
                        StockMovementErrorCode.STOCK_QUANT_NOT_FOUND,
                        "Stock quant not found: " + command.stockQuantId()));
        committableStockStore.lockSameSkuInFacility(quant.getId());
        stockRecountStore.open(
                quant.getOwnerId(),
                quant.getLocationId(),
                quant.getSkuCode(),
                new RecountReport(
                        command.requestId(),
                        RecountCause.REQUESTED,
                        null,
                        command.reason(),
                        command.requestedAt(),
                        command.userId()));
    }
}
