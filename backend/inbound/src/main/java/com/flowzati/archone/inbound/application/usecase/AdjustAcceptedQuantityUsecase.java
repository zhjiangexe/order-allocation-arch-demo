package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inbound.application.invocation.AdjustAcceptedQuantityCommand;
import com.flowzati.archone.inbound.application.service.InboundOrderUpdateService;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.valueobject.ActionStamp;
import com.flowzati.archone.inbound.domain.valueobject.ReasonedAction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdjustAcceptedQuantityUsecase {

    private final InboundOrderUpdateService inboundOrderUpdateService;
    private final BusinessClock clock;

    public AdjustAcceptedQuantityUsecase(InboundOrderUpdateService inboundOrderUpdateService, BusinessClock clock) {
        this.inboundOrderUpdateService = inboundOrderUpdateService;
        this.clock = clock;
    }

    @Transactional
    public InboundOrder adjust(AdjustAcceptedQuantityCommand command) {
        ReasonedAction action =
                new ReasonedAction(command.reason(), new ActionStamp(clock.instant(), command.userId()));
        return inboundOrderUpdateService.updateArrival(
                command.inboundOrderId(),
                command.arrivalId(),
                command.owners(),
                order -> order.adjustAcceptedQuantity(
                        command.arrivalId(),
                        IdGenerator.nextId(),
                        command.skuCode(),
                        command.acceptedQuantity(),
                        command.moreExpected(),
                        action));
    }
}
