package com.flowzati.archone.outbound.picking.application.usecase;

import com.flowzati.archone.outbound.picking.application.invocation.MarkPickShortageWaitingCommand;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 別格也沒有貨：標成等補貨。重送或工作已取消時不做任何事。 */
@Service
public class MarkPickShortageWaitingUsecase {

    private final PickingWorkStore pickingWorkStore;

    public MarkPickShortageWaitingUsecase(PickingWorkStore pickingWorkStore) {
        this.pickingWorkStore = pickingWorkStore;
    }

    @Transactional
    public void handle(MarkPickShortageWaitingCommand command) {
        PickingWork work = pickingWorkStore
                .findByPickTaskId(command.pickTaskId())
                .orElseThrow(() -> new IllegalStateException("PickingWork not found: " + command.pickTaskId()));
        if (work.markWaitingForStock(command.pickTaskId())) {
            pickingWorkStore.save(work);
        }
    }
}
