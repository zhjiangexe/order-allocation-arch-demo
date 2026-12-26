package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inbound.application.invocation.WithdrawArrivalCommand;
import com.flowzati.archone.inbound.application.service.InboundOrderUpdateService;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.valueobject.ActionStamp;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WithdrawArrivalUsecase {

    private final InboundOrderUpdateService inboundOrderUpdateService;
    private final BusinessClock clock;

    public WithdrawArrivalUsecase(InboundOrderUpdateService inboundOrderUpdateService, BusinessClock clock) {
        this.inboundOrderUpdateService = inboundOrderUpdateService;
        this.clock = clock;
    }

    @Transactional
    public InboundOrder withdraw(WithdrawArrivalCommand command) {
        ActionStamp stamp = new ActionStamp(clock.instant(), command.userId());
        return inboundOrderUpdateService.updateArrival(
                command.inboundOrderId(),
                command.arrivalId(),
                command.owners(),
                order -> order.withdrawArrival(command.arrivalId(), stamp));
    }
}
