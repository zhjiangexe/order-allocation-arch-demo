package com.flowzati.archone.inventory.allocation.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.allocation.application.invocation.AssignStockLocationsCommand;
import com.flowzati.archone.inventory.allocation.application.result.StockLocationAssignment;
import com.flowzati.archone.inventory.allocation.application.service.StockAssignmentService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 出貨單放行後，為整張單決定從哪些儲位拿貨。 */
@Service
public class AssignStockLocationsUsecase {

    private final StockAssignmentService stockAssignmentService;
    private final BusinessClock clock;

    public AssignStockLocationsUsecase(StockAssignmentService stockAssignmentService, BusinessClock clock) {
        this.stockAssignmentService = stockAssignmentService;
        this.clock = clock;
    }

    @Transactional
    public StockLocationAssignment execute(AssignStockLocationsCommand command) {
        return stockAssignmentService.assign(
                command.stockOperationId(), command.releaseId(), clock.today(), clock.instant());
    }
}
