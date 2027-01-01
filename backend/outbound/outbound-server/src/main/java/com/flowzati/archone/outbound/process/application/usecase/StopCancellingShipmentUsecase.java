package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.picking.domain.entity.PickTask;
import com.flowzati.archone.outbound.process.application.invocation.StopCancellingShipmentCommand;
import com.flowzati.archone.outbound.putback.application.store.PutbackWorkStore;
import com.flowzati.archone.outbound.putback.domain.aggregate.PutbackWork;
import com.flowzati.archone.outbound.putback.domain.entity.PutbackLine;
import com.flowzati.archone.outbound.shipment.application.invocation.CompleteShipmentCancellationCommand;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.usecase.CompleteShipmentCancellationUsecase;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 已經開始揀的出貨單申請取消：立刻停下揀貨，揀貨的人可以去做下一張。
 *
 * <p>一件都還沒拿的單，取消當場完成；拿過貨的單要等人找到貨才算取消完成，因此產生放回工作。
 */
@Service
public class StopCancellingShipmentUsecase {

    private final PickingWorkStore pickingWorkStore;
    private final PutbackWorkStore putbackWorkStore;
    private final ShipmentRecordStore shipmentRecordStore;
    private final CompleteShipmentCancellationUsecase completeShipmentCancellationUsecase;

    public StopCancellingShipmentUsecase(
            PickingWorkStore pickingWorkStore,
            PutbackWorkStore putbackWorkStore,
            ShipmentRecordStore shipmentRecordStore,
            CompleteShipmentCancellationUsecase completeShipmentCancellationUsecase) {
        this.pickingWorkStore = pickingWorkStore;
        this.putbackWorkStore = putbackWorkStore;
        this.shipmentRecordStore = shipmentRecordStore;
        this.completeShipmentCancellationUsecase = completeShipmentCancellationUsecase;
    }

    /** 必須在受理取消的那個交易裡執行：兩邊一起成功或一起 rollback，不會留下半套狀態。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public void execute(StopCancellingShipmentCommand command) {
        PickingWork pickingWork = pickingWorkStore
                .findByShipmentId(command.shipmentId())
                .orElseThrow(() ->
                        new IllegalStateException("Started shipment has no picking work: " + command.shipmentId()));
        pickingWork.stopForCancellation();
        pickingWorkStore.save(pickingWork);

        List<PutbackLine> pickedLines = pickingWork.pickTasks().stream()
                .filter(task -> task.pickedQuantity() > 0)
                .map(StopCancellingShipmentUsecase::toPutbackLine)
                .toList();
        if (pickedLines.isEmpty()) {
            completeShipmentCancellationUsecase.execute(
                    new CompleteShipmentCancellationCommand(command.shipmentId(), command.stoppedAt(), List.of()));
            return;
        }
        putbackWorkStore.create(
                PutbackWork.start(IdGenerator.nextId(), command.shipmentId(), pickedLines, command.stoppedAt()));
        shipmentRecordStore.save(ShipmentRecord.forCancellation(
                command.shipmentId(), ShipmentRecordType.CANCELLATION_STARTED, command.cancellationRequestId()));
    }

    private static PutbackLine toPutbackLine(PickTask task) {
        return new PutbackLine(
                task.id(), task.skuCode(), task.sourceLocationId(), task.expiryDate(), task.pickedQuantity());
    }
}
