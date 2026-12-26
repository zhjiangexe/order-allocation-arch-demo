package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inbound.application.invocation.ConfirmArrivalCommand;
import com.flowzati.archone.inbound.application.service.InboundOrderUpdateService;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.enums.InboundErrorCode;
import com.flowzati.archone.inbound.domain.valueobject.ActionStamp;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConfirmArrivalUsecase {

    private final InboundOrderUpdateService inboundOrderUpdateService;
    private final InboundOrderStore inboundOrderStore;
    private final BusinessClock clock;

    public ConfirmArrivalUsecase(
            InboundOrderUpdateService inboundOrderUpdateService,
            InboundOrderStore inboundOrderStore,
            BusinessClock clock) {
        this.inboundOrderUpdateService = inboundOrderUpdateService;
        this.inboundOrderStore = inboundOrderStore;
        this.clock = clock;
    }

    @Transactional
    public InboundOrder confirm(ConfirmArrivalCommand command) {
        ActionStamp stamp = new ActionStamp(clock.instant(), command.userId());
        return inboundOrderUpdateService.update(command.inboundOrderId(), command.owners(), order -> {
            // 編號由呼叫端產生；存檔以編號比對，用到別張單的編號會把那筆資料搬過來。
            if (order.arrival(command.arrivalId()).isEmpty() && inboundOrderStore.existsArrival(command.arrivalId())) {
                throw new ApplicationConflictException(
                        InboundErrorCode.REQUEST_CONFLICT,
                        "Arrival belongs to another inbound order: " + command.arrivalId());
            }
            order.confirmArrival(command.arrivalId(), stamp);
        });
    }
}
