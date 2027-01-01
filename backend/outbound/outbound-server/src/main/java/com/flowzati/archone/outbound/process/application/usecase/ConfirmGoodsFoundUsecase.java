package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.process.application.invocation.ConfirmGoodsFoundCommand;
import com.flowzati.archone.outbound.process.application.result.PutbackWorkView;
import com.flowzati.archone.outbound.process.application.service.PutbackService;
import com.flowzati.archone.outbound.process.application.service.PutbackService.LockedPutbackWork;
import com.flowzati.archone.outbound.process.application.store.PutbackWorkViewStore;
import com.flowzati.archone.outbound.putback.application.event.UnreturnedGoodsReported;
import com.flowzati.archone.outbound.putback.application.port.UnreturnedGoodsReportedPublisher;
import com.flowzati.archone.outbound.putback.application.store.PutbackRecordStore;
import com.flowzati.archone.outbound.putback.application.store.PutbackWorkStore;
import com.flowzati.archone.outbound.putback.domain.aggregate.PutbackWork;
import com.flowzati.archone.outbound.putback.domain.valueobject.PutbackRecord;
import com.flowzati.archone.outbound.shipment.application.invocation.CompleteShipmentCancellationCommand;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.usecase.CompleteShipmentCancellationUsecase;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.valueobject.PickedGoods;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 找到取消的單拿走的貨：出貨單完成取消，沒拿的庫存立刻空出來；找到的繼續占住，等放回儲位；沒找到的通知庫存把原來的儲位列入複查。
 */
@Service
public class ConfirmGoodsFoundUsecase {

    private final PutbackService putbackService;
    private final PutbackWorkStore putbackWorkStore;
    private final PutbackRecordStore putbackRecordStore;
    private final PickingWorkStore pickingWorkStore;
    private final ShipmentRecordStore shipmentRecordStore;
    private final CompleteShipmentCancellationUsecase completeShipmentCancellationUsecase;
    private final UnreturnedGoodsReportedPublisher unreturnedGoodsReportedPublisher;
    private final PutbackWorkViewStore putbackWorkViewStore;

    public ConfirmGoodsFoundUsecase(
            PutbackService putbackService,
            PutbackWorkStore putbackWorkStore,
            PutbackRecordStore putbackRecordStore,
            PickingWorkStore pickingWorkStore,
            ShipmentRecordStore shipmentRecordStore,
            CompleteShipmentCancellationUsecase completeShipmentCancellationUsecase,
            UnreturnedGoodsReportedPublisher unreturnedGoodsReportedPublisher,
            PutbackWorkViewStore putbackWorkViewStore) {
        this.putbackService = putbackService;
        this.putbackWorkStore = putbackWorkStore;
        this.putbackRecordStore = putbackRecordStore;
        this.pickingWorkStore = pickingWorkStore;
        this.shipmentRecordStore = shipmentRecordStore;
        this.completeShipmentCancellationUsecase = completeShipmentCancellationUsecase;
        this.unreturnedGoodsReportedPublisher = unreturnedGoodsReportedPublisher;
        this.putbackWorkViewStore = putbackWorkViewStore;
    }

    @Transactional
    public PutbackWorkView handle(ConfirmGoodsFoundCommand command) {
        LockedPutbackWork locked = putbackService.lock(command.putbackWorkId(), command.owners());
        PutbackWork work = locked.work();
        List<PutbackRecord> records = work.confirmFound(command.foundGoods(), command.userId(), command.foundAt());
        if (!records.isEmpty()) {
            putbackWorkStore.save(work);
            records.forEach(putbackRecordStore::save);
            shipmentRecordStore.save(
                    ShipmentRecord.by(work.shipmentId(), ShipmentRecordType.GOODS_FOUND, command.userId()));
            completeShipmentCancellationUsecase.execute(new CompleteShipmentCancellationCommand(
                    work.shipmentId(), command.foundAt(), pickedGoods(work.shipmentId())));
            // 庫存要先知道取消時占住了哪些貨，才知道少的是哪一格，所以在取消之後發布。
            records.forEach(found -> reportMissing(work, found, locked.shipment()));
        }
        return putbackWorkViewStore.get(work.id());
    }

    private void reportMissing(PutbackWork work, PutbackRecord found, Shipment shipment) {
        int missing = work.findLine(found.pickTaskId()).orElseThrow().missingQuantity();
        if (missing > 0) {
            unreturnedGoodsReportedPublisher.publish(new UnreturnedGoodsReported(
                    found.id(),
                    shipment.id(),
                    shipment.stockOperationId(),
                    shipment.orderId(),
                    found.pickTaskId(),
                    missing,
                    found.reason(),
                    found.recordedAt(),
                    found.userId()));
        }
    }

    private List<PickedGoods> pickedGoods(UUID shipmentId) {
        return pickingWorkStore.findByShipmentId(shipmentId).map(PickingWork::pickTasks).orElseThrow().stream()
                .filter(task -> task.pickedQuantity() > 0)
                .map(task -> new PickedGoods(
                        task.id(), task.moveId(), task.sourceLocationId(), task.expiryDate(), task.pickedQuantity()))
                .toList();
    }
}
