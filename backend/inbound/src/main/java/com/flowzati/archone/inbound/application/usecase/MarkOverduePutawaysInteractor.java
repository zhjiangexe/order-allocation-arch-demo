package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inbound.application.invocation.MarkPutawayNeedsAttentionCommand;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 找出超過期限仍未加進庫存的上架紀錄，標示需要處理。 */
public class MarkOverduePutawaysInteractor {

    private static final Logger log = LoggerFactory.getLogger(MarkOverduePutawaysInteractor.class);

    private final InboundOrderStore inboundOrderStore;
    private final MarkPutawayNeedsAttentionUsecase markPutawayNeedsAttentionUsecase;
    private final BusinessClock clock;
    private final Duration attentionAfter;

    public MarkOverduePutawaysInteractor(
            InboundOrderStore inboundOrderStore,
            MarkPutawayNeedsAttentionUsecase markPutawayNeedsAttentionUsecase,
            BusinessClock clock,
            Duration attentionAfter) {
        if (attentionAfter == null || !attentionAfter.isPositive()) {
            throw new IllegalArgumentException("Stock update wait must be positive");
        }
        this.inboundOrderStore = inboundOrderStore;
        this.markPutawayNeedsAttentionUsecase = markPutawayNeedsAttentionUsecase;
        this.clock = clock;
        this.attentionAfter = attentionAfter;
    }

    public void execute() {
        Instant startedAtOrBefore = clock.instant().minus(attentionAfter);
        for (UUID putawayId : inboundOrderStore.findPutawayIdsUpdatingStockSince(startedAtOrBefore)) {
            try {
                markPutawayNeedsAttentionUsecase.mark(
                        new MarkPutawayNeedsAttentionCommand(putawayId, startedAtOrBefore));
            } catch (RuntimeException exception) {
                // 隔離單筆，避免一筆異常擋住其他上架紀錄；下次掃描會再處理。
                log.atError()
                        .addKeyValue("putawayId", putawayId)
                        .setCause(exception)
                        .log("Marking a putaway as needing attention failed; deferred until the next scan");
            }
        }
    }
}
