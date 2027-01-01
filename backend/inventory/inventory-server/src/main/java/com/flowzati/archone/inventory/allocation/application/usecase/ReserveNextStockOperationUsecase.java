package com.flowzati.archone.inventory.allocation.application.usecase;

import com.flowzati.archone.inventory.allocation.application.invocation.ReserveNextStockOperationCommand;
import com.flowzati.archone.inventory.allocation.application.service.PickShortageService;
import com.flowzati.archone.inventory.allocation.application.service.StockReservationCoordinator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 庫存增加後的交易入口，供庫存增加事件與定時掃描共用：先補揀到一半缺貨的單，再保留等待中的單。 */
@Service
public class ReserveNextStockOperationUsecase {
    private final PickShortageService pickShortageService;
    private final StockReservationCoordinator coordinator;

    public ReserveNextStockOperationUsecase(
            PickShortageService pickShortageService, StockReservationCoordinator coordinator) {
        this.pickShortageService = pickShortageService;
        this.coordinator = coordinator;
    }

    /** 每次只嘗試一張需求；已有 Inbox 交易時加入，否則建立獨立交易。 */
    @Transactional
    public boolean execute(ReserveNextStockOperationCommand command) {
        return pickShortageService.fillNext(command.queueKey()) || coordinator.tryReserveNext(command.queueKey());
    }
}
