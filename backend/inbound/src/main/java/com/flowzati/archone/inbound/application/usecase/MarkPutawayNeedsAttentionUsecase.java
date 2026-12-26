package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.inbound.application.invocation.MarkPutawayNeedsAttentionCommand;
import com.flowzati.archone.inbound.application.service.InboundOrderUpdateService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 超過期限仍未加進庫存，標示需要處理。 */
@Service
public class MarkPutawayNeedsAttentionUsecase {

    private final InboundOrderUpdateService inboundOrderUpdateService;

    public MarkPutawayNeedsAttentionUsecase(InboundOrderUpdateService inboundOrderUpdateService) {
        this.inboundOrderUpdateService = inboundOrderUpdateService;
    }

    @Transactional
    public void mark(MarkPutawayNeedsAttentionCommand command) {
        inboundOrderUpdateService.updateOrderOfPutaway(
                command.putawayId(),
                order -> order.markNeedsAttention(command.putawayId(), command.startedAtOrBefore()));
    }
}
