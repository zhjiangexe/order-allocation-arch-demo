package com.flowzati.archone.outbound.picking.application.usecase;

import com.flowzati.archone.outbound.picking.application.event.PickingWorkStatusChanged;
import com.flowzati.archone.outbound.picking.application.invocation.StartPickingWorkCommand;
import com.flowzati.archone.outbound.picking.application.port.PickingWorkStatusChangedPublisher;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 由一個人或系統開始揀一張工作；人員與模擬作業共用。 */
@Service
public class StartPickingWorkUsecase {

    private final PickingWorkStore pickingWorkStore;
    private final PickingWorkStatusChangedPublisher pickingStatusChangedPublisher;

    public StartPickingWorkUsecase(
            PickingWorkStore pickingWorkStore, PickingWorkStatusChangedPublisher pickingStatusChangedPublisher) {
        this.pickingWorkStore = pickingWorkStore;
        this.pickingStatusChangedPublisher = pickingStatusChangedPublisher;
    }

    /** @return 是否由這次呼叫開始；同一個人重送時為 {@code false} */
    @Transactional
    public boolean handle(StartPickingWorkCommand command) {
        PickingWork work = pickingWorkStore
                .findById(command.pickingWorkId())
                .orElseThrow(() -> new IllegalStateException("PickingWork not found: " + command.pickingWorkId()));
        if (!work.start(command.pickerId(), command.startedAt())) {
            return false;
        }
        pickingWorkStore.save(work);
        pickingStatusChangedPublisher.publish(new PickingWorkStatusChanged(
                work.id(), work.shipmentId(), work.status(), command.startedAt(), command.pickerId()));
        return true;
    }
}
