package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.inbound.application.invocation.UpdateInboundOrderNoteCommand;
import com.flowzati.archone.inbound.application.service.InboundOrderUpdateService;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UpdateInboundOrderNoteUsecase {

    private final InboundOrderUpdateService inboundOrderUpdateService;

    public UpdateInboundOrderNoteUsecase(InboundOrderUpdateService inboundOrderUpdateService) {
        this.inboundOrderUpdateService = inboundOrderUpdateService;
    }

    @Transactional
    public InboundOrder update(UpdateInboundOrderNoteCommand command) {
        return inboundOrderUpdateService.update(
                command.inboundOrderId(), command.owners(), order -> order.updateNote(command.note()));
    }
}
