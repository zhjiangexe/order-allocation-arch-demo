package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inbound.application.invocation.CloseReceivingCommand;
import com.flowzati.archone.inbound.application.service.InboundOrderUpdateService;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.valueobject.ActionStamp;
import com.flowzati.archone.inbound.domain.valueobject.ReasonedAction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 結案：不再等下一車。 */
@Service
public class CloseReceivingUsecase {

    private final InboundOrderUpdateService inboundOrderUpdateService;
    private final BusinessClock clock;

    public CloseReceivingUsecase(InboundOrderUpdateService inboundOrderUpdateService, BusinessClock clock) {
        this.inboundOrderUpdateService = inboundOrderUpdateService;
        this.clock = clock;
    }

    @Transactional
    public InboundOrder close(CloseReceivingCommand command) {
        ReasonedAction action =
                new ReasonedAction(command.reason(), new ActionStamp(clock.instant(), command.userId()));
        return inboundOrderUpdateService.update(
                command.inboundOrderId(), command.owners(), order -> order.closeReceiving(action));
    }
}
