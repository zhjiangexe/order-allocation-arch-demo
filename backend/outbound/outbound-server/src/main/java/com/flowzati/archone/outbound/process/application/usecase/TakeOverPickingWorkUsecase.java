package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.process.application.enums.PickingProcessErrorCode;
import com.flowzati.archone.outbound.process.application.invocation.TakeOverPickingWorkCommand;
import com.flowzati.archone.outbound.process.application.store.PickingQueueStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 接手別人還沒揀完的工作，要寫原因；已確認的任務留著原本確認的人，原本的人之後再確認會被拒絕。
 *
 * <p>一個人手上同時只有一張工作：自己那張還沒揀完時不能接手。
 */
@Service
public class TakeOverPickingWorkUsecase {

    private final PickingWorkStore pickingWorkStore;
    private final ShipmentStore shipmentStore;
    private final PickingQueueStore pickingQueueStore;
    private final ShipmentRecordStore shipmentRecordStore;

    public TakeOverPickingWorkUsecase(
            PickingWorkStore pickingWorkStore,
            ShipmentStore shipmentStore,
            PickingQueueStore pickingQueueStore,
            ShipmentRecordStore shipmentRecordStore) {
        this.pickingWorkStore = pickingWorkStore;
        this.shipmentStore = shipmentStore;
        this.pickingQueueStore = pickingQueueStore;
        this.shipmentRecordStore = shipmentRecordStore;
    }

    /** @return 是否由這次呼叫換人；工作本來就在這個人手上時為 {@code false}，不會多一筆紀錄 */
    @Transactional
    public boolean execute(TakeOverPickingWorkCommand command) {
        PickingWork work = pickingWorkStore
                .findById(command.pickingWorkId())
                .orElseThrow(() -> new NotFoundException(
                        PickingProcessErrorCode.PICKING_WORK_NOT_FOUND,
                        "Picking work not found: " + command.pickingWorkId()));
        Shipment shipment = shipmentStore
                .findById(work.shipmentId())
                .orElseThrow(() -> new IllegalStateException("Shipment not found: " + work.shipmentId()));
        command.owners().requireAccess(shipment.ownerId());
        if (shipment.isStoppedByCancellation()) {
            throw new ApplicationConflictException(
                    PickingProcessErrorCode.STOPPED_BY_CANCELLATION,
                    "Shipment cancellation was requested; picking stopped: " + shipment.id());
        }
        if (work.isHeldBy(command.pickerId())) {
            return false;
        }
        pickingQueueStore.serializeClaimsOf(command.pickerId());
        if (pickingQueueStore
                .findUnfinishedWorkId(command.pickerId(), shipment.facilityId())
                .isPresent()) {
            throw new ApplicationConflictException(
                    PickingProcessErrorCode.PICKER_HAS_UNFINISHED_WORK,
                    "Finish the picking work in hand before taking over another one");
        }
        work.takeOver(command.pickerId());
        pickingWorkStore.save(work);
        shipmentRecordStore.save(ShipmentRecord.withReason(
                shipment.id(), ShipmentRecordType.PICKING_TAKEN_OVER, command.pickerId(), command.reason()));
        return true;
    }
}
