package com.flowzati.archone.inventory.allocation.application.usecase;

import com.flowzati.archone.inventory.allocation.application.invocation.ReserveNextStockOperationCommand;
import com.flowzati.archone.inventory.allocation.application.service.StockReservationCoordinator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 單次補保留的交易入口，供庫存增加事件與定時掃描共用。 */
@Service
public class ReserveNextStockOperationUsecase {
    private final StockReservationCoordinator coordinator;

    public ReserveNextStockOperationUsecase(StockReservationCoordinator coordinator) {
        this.coordinator = coordinator;
    }

    /** 每次只嘗試一張需求；已有 Inbox 交易時加入，否則建立獨立交易。 */
    @Transactional
    public boolean execute(ReserveNextStockOperationCommand command) {
        return coordinator.tryReserveNext(command.queueKey());
    }
}
