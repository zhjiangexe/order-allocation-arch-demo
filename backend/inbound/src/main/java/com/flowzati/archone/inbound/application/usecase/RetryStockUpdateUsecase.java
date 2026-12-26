package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inbound.application.enums.InboundApplicationErrorCode;
import com.flowzati.archone.inbound.application.event.PutawayConfirmed;
import com.flowzati.archone.inbound.application.invocation.RetryStockUpdateCommand;
import com.flowzati.archone.inbound.application.port.PutawayConfirmedPublisher;
import com.flowzati.archone.inbound.application.service.InboundOrderUpdateService;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.entity.Putaway;
import com.flowzati.archone.inbound.domain.valueobject.ActionStamp;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 人員排除問題後要求重試：重新計算期限並再發布一次。仍在更新中或已入庫存時不重複執行。 */
@Service
public class RetryStockUpdateUsecase {

    private final InboundOrderUpdateService inboundOrderUpdateService;
    private final PutawayConfirmedPublisher putawayConfirmedPublisher;
    private final BusinessClock clock;

    public RetryStockUpdateUsecase(
            InboundOrderUpdateService inboundOrderUpdateService,
            PutawayConfirmedPublisher putawayConfirmedPublisher,
            BusinessClock clock) {
        this.inboundOrderUpdateService = inboundOrderUpdateService;
        this.putawayConfirmedPublisher = putawayConfirmedPublisher;
        this.clock = clock;
    }

    @Transactional
    public InboundOrder retry(RetryStockUpdateCommand command) {
        return inboundOrderUpdateService.updateArrival(
                command.inboundOrderId(), command.arrivalId(), command.owners(), order -> {
                    Putaway putaway = order.arrival(command.arrivalId())
                            .flatMap(arrival -> arrival.putaway(command.putawayId()))
                            .orElseThrow(() -> new NotFoundException(
                                    InboundApplicationErrorCode.PUTAWAY_NOT_FOUND,
                                    "Putaway not found: " + command.putawayId()));
                    if (order.retryStockUpdate(putaway.id(), new ActionStamp(clock.instant(), command.userId()))) {
                        putawayConfirmedPublisher.publish(PutawayConfirmed.of(order, putaway));
                    }
                });
    }
}
