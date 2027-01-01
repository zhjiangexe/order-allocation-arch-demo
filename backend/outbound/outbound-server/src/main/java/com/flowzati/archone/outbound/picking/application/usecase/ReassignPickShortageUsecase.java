package com.flowzati.archone.outbound.picking.application.usecase;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.outbound.picking.application.invocation.ReassignPickShortageCommand;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.picking.domain.entity.PickTask;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 缺的數量改從別格拿：在同一張工作加上新的揀貨任務。重送或工作已取消時不做任何事。 */
@Service
public class ReassignPickShortageUsecase {

    private final PickingWorkStore pickingWorkStore;

    public ReassignPickShortageUsecase(PickingWorkStore pickingWorkStore) {
        this.pickingWorkStore = pickingWorkStore;
    }

    @Transactional
    public void handle(ReassignPickShortageCommand command) {
        PickingWork work = pickingWorkStore
                .findByPickTaskId(command.pickTaskId())
                .orElseThrow(() -> new IllegalStateException("PickingWork not found: " + command.pickTaskId()));
        PickTask shortTask = work.pickTasks().stream()
                .filter(task -> task.id().equals(command.pickTaskId()))
                .findFirst()
                .orElseThrow();
        boolean reassigned = work.reassignShortage(
                shortTask.id(),
                command.picks().stream()
                        .map(pick -> new PickTask(
                                IdGenerator.nextId(),
                                shortTask.orderLineId(),
                                shortTask.moveId(),
                                shortTask.skuCode(),
                                pick.locationId(),
                                pick.quantity(),
                                pick.expiryDate(),
                                pick.mixedExpiry()))
                        .toList());
        if (reassigned) {
            pickingWorkStore.save(work);
        }
    }
}
