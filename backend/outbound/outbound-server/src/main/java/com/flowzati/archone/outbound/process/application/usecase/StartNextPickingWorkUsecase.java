package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.outbound.picking.application.invocation.StartPickingWorkCommand;
import com.flowzati.archone.outbound.picking.application.usecase.StartPickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.invocation.StartNextPickingWorkCommand;
import com.flowzati.archone.outbound.process.application.result.PickingWorkView;
import com.flowzati.archone.outbound.process.application.service.PickingWorkViewService;
import com.flowzati.archone.outbound.process.application.store.PickingQueueStore;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 人員按「開始揀貨」：手上有還沒揀完的工作就接著做，沒有就領佇列的下一張。
 *
 * <p>重新整理或重送都拿到同一張；兩個人同時按，各自拿到不同的單。
 */
@Service
public class StartNextPickingWorkUsecase {

    private final PickingQueueStore pickingQueueStore;
    private final StartPickingWorkUsecase startPickingWorkUsecase;
    private final PickingWorkViewService pickingWorkViewService;

    public StartNextPickingWorkUsecase(
            PickingQueueStore pickingQueueStore,
            StartPickingWorkUsecase startPickingWorkUsecase,
            PickingWorkViewService pickingWorkViewService) {
        this.pickingQueueStore = pickingQueueStore;
        this.startPickingWorkUsecase = startPickingWorkUsecase;
        this.pickingWorkViewService = pickingWorkViewService;
    }

    /** @return 現在要揀的工作；佇列沒有可以揀的單時是空的 */
    @Transactional
    public Optional<PickingWorkView> handle(StartNextPickingWorkCommand command) {
        pickingQueueStore.serializeClaimsOf(command.pickerId());
        Optional<UUID> unfinished = pickingQueueStore.findUnfinishedWorkId(command.pickerId(), command.facilityId());
        if (unfinished.isPresent()) {
            return unfinished.map(pickingWorkViewService::view);
        }
        Optional<UUID> next = pickingQueueStore.lockNextUnstartedWorkId(command.facilityId(), command.owners());
        next.ifPresent(pickingWorkId -> startPickingWorkUsecase.handle(
                new StartPickingWorkCommand(pickingWorkId, command.pickerId(), command.startedAt())));
        return next.map(pickingWorkViewService::view);
    }
}
