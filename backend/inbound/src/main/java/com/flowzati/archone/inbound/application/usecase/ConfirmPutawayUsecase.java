package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inbound.application.event.PutawayConfirmed;
import com.flowzati.archone.inbound.application.invocation.ConfirmPutawayCommand;
import com.flowzati.archone.inbound.application.port.PutawayConfirmedPublisher;
import com.flowzati.archone.inbound.application.service.InboundOrderUpdateService;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.entity.Putaway;
import com.flowzati.archone.inbound.domain.enums.InboundErrorCode;
import com.flowzati.archone.inbound.domain.valueobject.ActionStamp;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 記錄一次上架並發布；增加庫存由 inventory 負責，得知結果前停在庫存更新中。 */
@Service
public class ConfirmPutawayUsecase {

    private final InboundOrderUpdateService inboundOrderUpdateService;
    private final InboundOrderStore inboundOrderStore;
    private final PutawayConfirmedPublisher putawayConfirmedPublisher;
    private final BusinessClock clock;

    public ConfirmPutawayUsecase(
            InboundOrderUpdateService inboundOrderUpdateService,
            InboundOrderStore inboundOrderStore,
            PutawayConfirmedPublisher putawayConfirmedPublisher,
            BusinessClock clock) {
        this.inboundOrderUpdateService = inboundOrderUpdateService;
        this.inboundOrderStore = inboundOrderStore;
        this.putawayConfirmedPublisher = putawayConfirmedPublisher;
        this.clock = clock;
    }

    @Transactional
    public InboundOrder confirm(ConfirmPutawayCommand command) {
        Putaway putaway = Putaway.confirmed(
                command.putawayId(),
                command.skuCode(),
                command.locationId(),
                command.inDate(),
                command.expiryDate(),
                command.quantity(),
                new ActionStamp(clock.instant(), command.userId()));
        return inboundOrderUpdateService.updateArrival(
                command.inboundOrderId(), command.arrivalId(), command.owners(), order -> {
                    boolean recorded = order.putaway(putaway.id()).isPresent();
                    // 編號由呼叫端產生；存檔以編號比對，用到別張單的編號會把那筆資料搬過來。
                    if (!recorded && inboundOrderStore.existsPutaway(putaway.id())) {
                        throw new ApplicationConflictException(
                                InboundErrorCode.REQUEST_CONFLICT,
                                "Putaway belongs to another inbound order: " + command.putawayId());
                    }
                    order.confirmPutaway(command.arrivalId(), putaway, command.overageReason(), IdGenerator.nextId());
                    if (!recorded) {
                        putawayConfirmedPublisher.publish(PutawayConfirmed.of(order, putaway));
                    }
                });
    }
}
