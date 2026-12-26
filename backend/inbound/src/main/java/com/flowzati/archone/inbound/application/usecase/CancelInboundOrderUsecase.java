package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inbound.application.invocation.CancelInboundOrderCommand;
import com.flowzati.archone.inbound.application.service.InboundOrderUpdateService;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.valueobject.ActionStamp;
import com.flowzati.archone.inbound.domain.valueobject.ReasonedAction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CancelInboundOrderUsecase {

    private final InboundOrderUpdateService inboundOrderUpdateService;
    private final BusinessClock clock;

    public CancelInboundOrderUsecase(InboundOrderUpdateService inboundOrderUpdateService, BusinessClock clock) {
        this.inboundOrderUpdateService = inboundOrderUpdateService;
        this.clock = clock;
    }

    @Transactional
    public InboundOrder cancel(CancelInboundOrderCommand command) {
        ReasonedAction action =
                new ReasonedAction(command.reason(), new ActionStamp(clock.instant(), command.userId()));
        return inboundOrderUpdateService.update(
                command.inboundOrderId(), command.owners(), order -> order.cancel(action));
    }
}
