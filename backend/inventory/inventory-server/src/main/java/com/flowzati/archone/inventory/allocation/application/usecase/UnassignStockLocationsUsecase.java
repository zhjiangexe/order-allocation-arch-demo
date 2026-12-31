package com.flowzati.archone.inventory.allocation.application.usecase;

import com.flowzati.archone.inventory.allocation.application.invocation.UnassignStockLocationsCommand;
import com.flowzati.archone.inventory.allocation.application.service.StockAssignmentService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 出貨單收回後，把整張單退回「已保留、還沒指定儲位」；下次放行時重新決定儲位。 */
@Service
public class UnassignStockLocationsUsecase {

    private final StockAssignmentService stockAssignmentService;

    public UnassignStockLocationsUsecase(StockAssignmentService stockAssignmentService) {
        this.stockAssignmentService = stockAssignmentService;
    }

    /** @return 是否由這次呼叫拿掉儲位；本來就沒有指定儲位時為 {@code false} */
    @Transactional
    public boolean execute(UnassignStockLocationsCommand command) {
        return stockAssignmentService.unassign(command.stockOperationId());
    }
}
