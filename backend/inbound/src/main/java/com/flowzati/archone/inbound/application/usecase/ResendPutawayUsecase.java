package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.inbound.application.event.PutawayConfirmed;
import com.flowzati.archone.inbound.application.invocation.ResendPutawayCommand;
import com.flowzati.archone.inbound.application.port.PutawayConfirmedPublisher;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import com.flowzati.archone.inbound.domain.enums.PutawayStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 重新發布仍在等庫存增加的上架紀錄；庫存以上架紀錄編號避免重複增加。 */
@Service
public class ResendPutawayUsecase {

    private final InboundOrderStore inboundOrderStore;
    private final PutawayConfirmedPublisher putawayConfirmedPublisher;

    public ResendPutawayUsecase(
            InboundOrderStore inboundOrderStore, PutawayConfirmedPublisher putawayConfirmedPublisher) {
        this.inboundOrderStore = inboundOrderStore;
        this.putawayConfirmedPublisher = putawayConfirmedPublisher;
    }

    @Transactional
    public void resend(ResendPutawayCommand command) {
        inboundOrderStore
                .findIdByPutawayId(command.putawayId())
                .flatMap(inboundOrderStore::findById)
                .ifPresent(order -> order.putaway(command.putawayId())
                        .filter(putaway -> putaway.status() == PutawayStatus.STOCK_UPDATING)
                        .ifPresent(putaway -> putawayConfirmedPublisher.publish(PutawayConfirmed.of(order, putaway))));
    }
}
