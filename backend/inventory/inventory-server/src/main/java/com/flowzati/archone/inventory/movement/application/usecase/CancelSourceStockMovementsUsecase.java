package com.flowzati.archone.inventory.movement.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.movement.application.enums.StockOperationCancellationStatus;
import com.flowzati.archone.inventory.movement.application.invocation.CancelSourceStockMovementsCommand;
import com.flowzati.archone.inventory.movement.application.service.StockOperationCancellationService;
import com.flowzati.archone.inventory.movement.application.store.StockOperationStore;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockOperation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 訂單取消後放掉它保留的庫存；已經指定儲位的單由倉庫回報後才取消，見 {@link CancelStockOperationUsecase}。 */
@Service
public class CancelSourceStockMovementsUsecase {

    private final StockOperationStore stockOperationStore;
    private final StockOperationCancellationService stockOperationCancellationService;
    private final BusinessClock clock;

    public CancelSourceStockMovementsUsecase(
            StockOperationStore stockOperationStore,
            StockOperationCancellationService stockOperationCancellationService,
            BusinessClock clock) {
        this.stockOperationStore = stockOperationStore;
        this.stockOperationCancellationService = stockOperationCancellationService;
        this.clock = clock;
    }

    @Transactional
    public StockOperationCancellationStatus execute(CancelSourceStockMovementsCommand command) {
        return stockOperationStore
                .findBySource(command.source())
                .map(StockOperation::id)
                .map(stockOperationId ->
                        stockOperationCancellationService.cancelIfUnassigned(stockOperationId, clock.instant()))
                .orElse(StockOperationCancellationStatus.CANCELLED);
    }
}
