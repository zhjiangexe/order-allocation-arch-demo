package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inbound.application.invocation.ResendPutawayCommand;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 定期重新發布等了一段時間仍未加進庫存的上架紀錄；標示需要處理後就停止。 */
public class ResendPendingPutawaysInteractor {

    private static final Logger log = LoggerFactory.getLogger(ResendPendingPutawaysInteractor.class);

    private final InboundOrderStore inboundOrderStore;
    private final ResendPutawayUsecase resendPutawayUsecase;
    private final BusinessClock clock;
    private final Duration resendAfter;

    public ResendPendingPutawaysInteractor(
            InboundOrderStore inboundOrderStore,
            ResendPutawayUsecase resendPutawayUsecase,
            BusinessClock clock,
            Duration resendAfter) {
        if (resendAfter == null || !resendAfter.isPositive()) {
            throw new IllegalArgumentException("Stock update wait must be positive");
        }
        this.inboundOrderStore = inboundOrderStore;
        this.resendPutawayUsecase = resendPutawayUsecase;
        this.clock = clock;
        this.resendAfter = resendAfter;
    }

    public void execute() {
        Instant startedAtOrBefore = clock.instant().minus(resendAfter);
        for (UUID putawayId : inboundOrderStore.findPutawayIdsUpdatingStockSince(startedAtOrBefore)) {
            try {
                resendPutawayUsecase.resend(new ResendPutawayCommand(putawayId));
            } catch (RuntimeException exception) {
                // 隔離單筆，避免一筆異常擋住其他上架紀錄；下次掃描會再處理。
                log.atError()
                        .addKeyValue("putawayId", putawayId)
                        .setCause(exception)
                        .log("Putaway resend failed; deferred until the next scan");
            }
        }
    }
}
