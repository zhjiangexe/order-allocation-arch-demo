package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.process.application.enums.PickingProcessErrorCode;
import com.flowzati.archone.outbound.process.application.invocation.PausePickingWorkCommand;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 只剩缺的貨時，揀貨的人把已揀的貨放到暫放位置，這張單停下來等補貨，他可以去領下一張。
 *
 * <p>補到貨後這張單回到待揀清單，由下一個領到的人只揀缺的數量。
 */
@Service
public class PausePickingWorkUsecase {

    private final PickingWorkStore pickingWorkStore;
    private final ShipmentStore shipmentStore;
    private final ShipmentRecordStore shipmentRecordStore;

    public PausePickingWorkUsecase(
            PickingWorkStore pickingWorkStore, ShipmentStore shipmentStore, ShipmentRecordStore shipmentRecordStore) {
        this.pickingWorkStore = pickingWorkStore;
        this.shipmentStore = shipmentStore;
        this.shipmentRecordStore = shipmentRecordStore;
    }

    /** @return 是否由這次呼叫停下；已經停下時為 {@code false}，不會多一筆紀錄 */
    @Transactional
    public boolean execute(PausePickingWorkCommand command) {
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
        if (!work.pause(command.pickerId(), command.holdingPlace())) {
            return false;
        }
        pickingWorkStore.save(work);
        shipmentRecordStore.save(new ShipmentRecord(
                shipment.id(), ShipmentRecordType.PICKING_PAUSED, null, command.pickerId(), work.holdingPlace()));
        return true;
    }
}
