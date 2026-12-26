package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.inbound.application.invocation.MarkPutawayStockedCommand;
import com.flowzati.archone.inbound.application.service.InboundOrderUpdateService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 庫存已增加，把上架紀錄標示為已入庫存。直接收貨也會回報相同事件，不是上架紀錄的編號直接略過。 */
@Service
public class MarkPutawayStockedUsecase {

    private final InboundOrderUpdateService inboundOrderUpdateService;

    public MarkPutawayStockedUsecase(InboundOrderUpdateService inboundOrderUpdateService) {
        this.inboundOrderUpdateService = inboundOrderUpdateService;
    }

    @Transactional
    public void mark(MarkPutawayStockedCommand command) {
        inboundOrderUpdateService.updateOrderOfPutaway(
                command.putawayId(), order -> order.confirmStocked(command.putawayId()));
    }
}
