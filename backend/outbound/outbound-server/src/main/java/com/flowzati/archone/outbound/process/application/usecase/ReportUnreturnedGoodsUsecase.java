package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.outbound.process.application.invocation.ReportUnreturnedGoodsCommand;
import com.flowzati.archone.outbound.process.application.result.PutbackWorkView;
import com.flowzati.archone.outbound.process.application.service.PutbackService;
import com.flowzati.archone.outbound.process.application.store.PutbackWorkViewStore;
import com.flowzati.archone.outbound.putback.domain.aggregate.PutbackWork;
import com.flowzati.archone.outbound.putback.domain.enums.PutbackRecordType;
import com.flowzati.archone.outbound.putback.domain.valueobject.PutbackRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 回報放不回儲位的貨，例如搬回來才發現壞了；庫存繼續占住這幾件，等複查。 */
@Service
public class ReportUnreturnedGoodsUsecase {

    private final PutbackService putbackService;
    private final PutbackWorkViewStore putbackWorkViewStore;

    public ReportUnreturnedGoodsUsecase(PutbackService putbackService, PutbackWorkViewStore putbackWorkViewStore) {
        this.putbackService = putbackService;
        this.putbackWorkViewStore = putbackWorkViewStore;
    }

    @Transactional
    public PutbackWorkView handle(ReportUnreturnedGoodsCommand command) {
        PutbackWork work =
                putbackService.lock(command.putbackWorkId(), command.owners()).work();
        PutbackRecord unreturned = new PutbackRecord(
                command.reportId(),
                command.pickTaskId(),
                PutbackRecordType.UNRETURNED,
                command.quantity(),
                null,
                command.reason(),
                null,
                command.reportedAt(),
                command.userId());
        if (!putbackService.isRecorded(unreturned)) {
            work.leaveUnreturned(unreturned);
            putbackService.save(work, unreturned);
        }
        return putbackWorkViewStore.get(work.id());
    }
}
