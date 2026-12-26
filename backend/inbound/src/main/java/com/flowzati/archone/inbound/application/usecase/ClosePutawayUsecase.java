package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inbound.application.invocation.ClosePutawayCommand;
import com.flowzati.archone.inbound.application.service.InboundOrderUpdateService;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.valueobject.ActionStamp;
import com.flowzati.archone.inbound.domain.valueobject.ReasonedAction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 提前結束：剩餘良品不再上架。 */
@Service
public class ClosePutawayUsecase {

    private final InboundOrderUpdateService inboundOrderUpdateService;
    private final BusinessClock clock;

    public ClosePutawayUsecase(InboundOrderUpdateService inboundOrderUpdateService, BusinessClock clock) {
        this.inboundOrderUpdateService = inboundOrderUpdateService;
        this.clock = clock;
    }

    @Transactional
    public InboundOrder close(ClosePutawayCommand command) {
        ReasonedAction action =
                new ReasonedAction(command.reason(), new ActionStamp(clock.instant(), command.userId()));
        return inboundOrderUpdateService.updateArrival(
                command.inboundOrderId(),
                command.arrivalId(),
                command.owners(),
                order -> order.closePutaway(command.arrivalId(), action));
    }
}
