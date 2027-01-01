package com.flowzati.archone.inventory.movement.application.usecase;

import com.flowzati.archone.inventory.movement.application.enums.StockOperationCancellationStatus;
import com.flowzati.archone.inventory.movement.application.invocation.CancelStockOperationCommand;
import com.flowzati.archone.inventory.movement.application.service.StockOperationCancellationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 倉庫停下一張取消的單：沒揀的庫存立刻放掉，已揀的占住到放回儲位為止。 */
@Service
public class CancelStockOperationUsecase {

    private final StockOperationCancellationService stockOperationCancellationService;

    public CancelStockOperationUsecase(StockOperationCancellationService stockOperationCancellationService) {
        this.stockOperationCancellationService = stockOperationCancellationService;
    }

    @Transactional
    public StockOperationCancellationStatus execute(CancelStockOperationCommand command) {
        return stockOperationCancellationService.cancel(
                command.stockOperationId(), command.pickedGoods(), command.cancelledAt());
    }
}
