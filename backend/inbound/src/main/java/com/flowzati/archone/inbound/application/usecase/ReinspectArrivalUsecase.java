package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inbound.application.invocation.ReinspectArrivalCommand;
import com.flowzati.archone.inbound.application.service.InboundOrderUpdateService;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.valueobject.ActionStamp;
import com.flowzati.archone.inbound.domain.valueobject.ReasonedAction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 還沒有貨上架前，更正整車的驗收結果。 */
@Service
public class ReinspectArrivalUsecase {

    private final InboundOrderUpdateService inboundOrderUpdateService;
    private final BusinessClock clock;

    public ReinspectArrivalUsecase(InboundOrderUpdateService inboundOrderUpdateService, BusinessClock clock) {
        this.inboundOrderUpdateService = inboundOrderUpdateService;
        this.clock = clock;
    }

    @Transactional
    public InboundOrder reinspect(ReinspectArrivalCommand command) {
        ReasonedAction action =
                new ReasonedAction(command.reason(), new ActionStamp(clock.instant(), command.userId()));
        return inboundOrderUpdateService.updateArrival(
                command.inboundOrderId(),
                command.arrivalId(),
                command.owners(),
                order -> order.reinspect(command.arrivalId(), command.lines(), command.moreExpected(), action));
    }
}
