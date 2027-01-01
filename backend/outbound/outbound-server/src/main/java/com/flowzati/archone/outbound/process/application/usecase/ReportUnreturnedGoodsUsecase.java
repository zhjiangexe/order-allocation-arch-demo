package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.outbound.process.application.invocation.ReportUnreturnedGoodsCommand;
import com.flowzati.archone.outbound.process.application.result.PutbackWorkView;
import com.flowzati.archone.outbound.process.application.service.PutbackService;
import com.flowzati.archone.outbound.process.application.service.PutbackService.LockedPutbackWork;
import com.flowzati.archone.outbound.process.application.store.PutbackWorkViewStore;
import com.flowzati.archone.outbound.putback.application.event.UnreturnedGoodsReported;
import com.flowzati.archone.outbound.putback.application.port.UnreturnedGoodsReportedPublisher;
import com.flowzati.archone.outbound.putback.domain.aggregate.PutbackWork;
import com.flowzati.archone.outbound.putback.domain.enums.PutbackRecordType;
import com.flowzati.archone.outbound.putback.domain.valueobject.PutbackRecord;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 回報放不回儲位的貨，例如搬回來才發現壞了，並通知庫存把原來的儲位列入複查。 */
@Service
public class ReportUnreturnedGoodsUsecase {

    private final PutbackService putbackService;
    private final UnreturnedGoodsReportedPublisher unreturnedGoodsReportedPublisher;
    private final PutbackWorkViewStore putbackWorkViewStore;

    public ReportUnreturnedGoodsUsecase(
            PutbackService putbackService,
            UnreturnedGoodsReportedPublisher unreturnedGoodsReportedPublisher,
            PutbackWorkViewStore putbackWorkViewStore) {
        this.putbackService = putbackService;
        this.unreturnedGoodsReportedPublisher = unreturnedGoodsReportedPublisher;
        this.putbackWorkViewStore = putbackWorkViewStore;
    }

    @Transactional
    public PutbackWorkView handle(ReportUnreturnedGoodsCommand command) {
        LockedPutbackWork locked = putbackService.lock(command.putbackWorkId(), command.owners());
        PutbackWork work = locked.work();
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
            Shipment shipment = locked.shipment();
            unreturnedGoodsReportedPublisher.publish(new UnreturnedGoodsReported(
                    unreturned.id(),
                    shipment.id(),
                    shipment.stockOperationId(),
                    shipment.orderId(),
                    unreturned.pickTaskId(),
                    unreturned.quantity(),
                    unreturned.reason(),
                    unreturned.recordedAt(),
                    unreturned.userId()));
        }
        return putbackWorkViewStore.get(work.id());
    }
}
