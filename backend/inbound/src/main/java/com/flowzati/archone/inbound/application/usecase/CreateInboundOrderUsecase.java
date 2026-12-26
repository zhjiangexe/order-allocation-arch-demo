package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.foundation.error.AlreadyExistsException;
import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inbound.application.enums.InboundApplicationErrorCode;
import com.flowzati.archone.inbound.application.invocation.CreateInboundOrderCommand;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.enums.InboundErrorCode;
import com.flowzati.archone.inbound.domain.valueobject.ActionStamp;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreateInboundOrderUsecase {

    private final InboundOrderStore inboundOrderStore;
    private final BusinessClock clock;

    public CreateInboundOrderUsecase(InboundOrderStore inboundOrderStore, BusinessClock clock) {
        this.inboundOrderStore = inboundOrderStore;
        this.clock = clock;
    }

    /** 商品與倉庫是否屬於這個貨主由資料庫外鍵檢查。 */
    @Transactional
    public InboundOrder create(CreateInboundOrderCommand command) {
        InboundOrder order = InboundOrder.create(
                command.inboundOrderId(),
                command.ownerId(),
                command.facilityId(),
                command.externalOrderNo(),
                command.expectedArrivalDate(),
                command.lines(),
                command.note(),
                new ActionStamp(clock.instant(), command.userId()));
        Optional<InboundOrder> recorded = inboundOrderStore.findById(order.id());
        if (recorded.isPresent()) {
            if (!recorded.get().hasSameAnnouncement(order)) {
                throw new ApplicationConflictException(
                        InboundErrorCode.REQUEST_CONFLICT,
                        "Inbound order already has different content: " + order.id());
            }
            return recorded.get();
        }
        if (!command.duplicateOrderNoConfirmed()
                && inboundOrderStore.existsByExternalOrderNo(order.ownerId(), order.externalOrderNo())) {
            throw new AlreadyExistsException(
                    InboundApplicationErrorCode.EXTERNAL_ORDER_NO_EXISTS,
                    "Owner already has an inbound order with number: " + order.externalOrderNo());
        }
        inboundOrderStore.save(order);
        return order;
    }
}
