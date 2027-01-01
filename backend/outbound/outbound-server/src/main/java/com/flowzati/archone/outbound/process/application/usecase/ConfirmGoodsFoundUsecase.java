package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.process.application.invocation.ConfirmGoodsFoundCommand;
import com.flowzati.archone.outbound.process.application.result.PutbackWorkView;
import com.flowzati.archone.outbound.process.application.service.PutbackService;
import com.flowzati.archone.outbound.process.application.store.PutbackWorkViewStore;
import com.flowzati.archone.outbound.putback.application.store.PutbackRecordStore;
import com.flowzati.archone.outbound.putback.application.store.PutbackWorkStore;
import com.flowzati.archone.outbound.putback.domain.aggregate.PutbackWork;
import com.flowzati.archone.outbound.putback.domain.valueobject.PutbackRecord;
import com.flowzati.archone.outbound.shipment.application.invocation.CompleteShipmentCancellationCommand;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.usecase.CompleteShipmentCancellationUsecase;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.valueobject.PickedGoods;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 找到取消的單拿走的貨：出貨單完成取消，沒拿的庫存立刻空出來；拿走的（包含沒找到的）繼續占住，等放回儲位。
 */
@Service
public class ConfirmGoodsFoundUsecase {

    private final PutbackService putbackService;
    private final PutbackWorkStore putbackWorkStore;
    private final PutbackRecordStore putbackRecordStore;
    private final PickingWorkStore pickingWorkStore;
    private final ShipmentRecordStore shipmentRecordStore;
    private final CompleteShipmentCancellationUsecase completeShipmentCancellationUsecase;
    private final PutbackWorkViewStore putbackWorkViewStore;

    public ConfirmGoodsFoundUsecase(
            PutbackService putbackService,
            PutbackWorkStore putbackWorkStore,
            PutbackRecordStore putbackRecordStore,
            PickingWorkStore pickingWorkStore,
            ShipmentRecordStore shipmentRecordStore,
            CompleteShipmentCancellationUsecase completeShipmentCancellationUsecase,
            PutbackWorkViewStore putbackWorkViewStore) {
        this.putbackService = putbackService;
        this.putbackWorkStore = putbackWorkStore;
        this.putbackRecordStore = putbackRecordStore;
        this.pickingWorkStore = pickingWorkStore;
        this.shipmentRecordStore = shipmentRecordStore;
        this.completeShipmentCancellationUsecase = completeShipmentCancellationUsecase;
        this.putbackWorkViewStore = putbackWorkViewStore;
    }

    @Transactional
    public PutbackWorkView handle(ConfirmGoodsFoundCommand command) {
        PutbackWork work =
                putbackService.lock(command.putbackWorkId(), command.owners()).work();
        List<PutbackRecord> records = work.confirmFound(command.foundGoods(), command.userId(), command.foundAt());
        if (!records.isEmpty()) {
            putbackWorkStore.save(work);
            records.forEach(putbackRecordStore::save);
            shipmentRecordStore.save(
                    ShipmentRecord.by(work.shipmentId(), ShipmentRecordType.GOODS_FOUND, command.userId()));
            completeShipmentCancellationUsecase.execute(new CompleteShipmentCancellationCommand(
                    work.shipmentId(), command.foundAt(), pickedGoods(work.shipmentId())));
        }
        return putbackWorkViewStore.get(work.id());
    }

    private List<PickedGoods> pickedGoods(UUID shipmentId) {
        return pickingWorkStore.findByShipmentId(shipmentId).map(PickingWork::pickTasks).orElseThrow().stream()
                .filter(task -> task.pickedQuantity() > 0)
                .map(task -> new PickedGoods(
                        task.id(), task.moveId(), task.sourceLocationId(), task.expiryDate(), task.pickedQuantity()))
                .toList();
    }
}
