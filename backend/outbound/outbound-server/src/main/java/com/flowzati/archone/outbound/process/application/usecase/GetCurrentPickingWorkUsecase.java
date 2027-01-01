package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.outbound.process.application.invocation.GetCurrentPickingWorkQuery;
import com.flowzati.archone.outbound.process.application.result.PickingWorkView;
import com.flowzati.archone.outbound.process.application.service.PickingWorkViewService;
import com.flowzati.archone.outbound.process.application.store.PickingQueueStore;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 重新整理揀貨畫面時，找回這個人手上還沒揀完的工作；沒有的話，找揀到一半被取消、貨還沒交出來的那一張。 */
@Service
public class GetCurrentPickingWorkUsecase {

    private final PickingQueueStore pickingQueueStore;
    private final PickingWorkViewService pickingWorkViewService;

    public GetCurrentPickingWorkUsecase(
            PickingQueueStore pickingQueueStore, PickingWorkViewService pickingWorkViewService) {
        this.pickingQueueStore = pickingQueueStore;
        this.pickingWorkViewService = pickingWorkViewService;
    }

    @Transactional(readOnly = true)
    public Optional<PickingWorkView> find(GetCurrentPickingWorkQuery query) {
        return pickingQueueStore
                .findUnfinishedWorkId(query.pickerId(), query.facilityId())
                .or(() -> pickingQueueStore.findStoppedWorkId(query.pickerId(), query.facilityId()))
                .map(pickingWorkViewService::view);
    }
}
