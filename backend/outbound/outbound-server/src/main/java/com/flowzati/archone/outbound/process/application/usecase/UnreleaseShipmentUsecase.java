package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.process.application.invocation.UnreleaseShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.enums.ShipmentApplicationErrorCode;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentUnreleased;
import com.flowzati.archone.outbound.shipment.application.port.ShipmentUnreleasedPublisher;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentErrorCode;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 收回還沒開始揀的出貨單：回到待放行，刪除還沒開始的揀貨工作，並通知 Inventory 把已指定的儲位拿掉。
 *
 * <p>收回與開始揀貨同時發生時只有一方成功：開始揀貨先提交，收回會被拒絕；收回先提交，揀貨工作已不存在，
 * 那一次揀貨確認會失敗。出貨單有版本號，兩邊都讀到舊資料時後提交的一方失敗。
 */
@Service
public class UnreleaseShipmentUsecase {

    private final ShipmentStore shipmentStore;
    private final PickingWorkStore pickingWorkStore;
    private final ShipmentRecordStore shipmentRecordStore;
    private final ShipmentUnreleasedPublisher shipmentUnreleasedPublisher;

    public UnreleaseShipmentUsecase(
            ShipmentStore shipmentStore,
            PickingWorkStore pickingWorkStore,
            ShipmentRecordStore shipmentRecordStore,
            ShipmentUnreleasedPublisher shipmentUnreleasedPublisher) {
        this.shipmentStore = shipmentStore;
        this.pickingWorkStore = pickingWorkStore;
        this.shipmentRecordStore = shipmentRecordStore;
        this.shipmentUnreleasedPublisher = shipmentUnreleasedPublisher;
    }

    /** @return 是否由這次呼叫收回；本來就不在放行狀態時為 {@code false}，不會多一筆紀錄 */
    @Transactional
    public boolean execute(UnreleaseShipmentCommand command) {
        Shipment shipment = shipmentStore
                .findById(command.shipmentId())
                .orElseThrow(() -> new NotFoundException(
                        ShipmentApplicationErrorCode.SHIPMENT_NOT_FOUND,
                        "Shipment not found: " + command.shipmentId()));
        command.owners().requireAccess(shipment.ownerId());
        UUID waveId = shipment.waveId();
        if (!shipment.unrelease()) {
            return false;
        }
        pickingWorkStore.findByShipmentId(shipment.id()).ifPresent(work -> {
            if (!work.isUnstarted()) {
                // 讀出貨單之後才有人開始揀：跟「已經開始揀」同一個回覆。
                throw new ApplicationConflictException(
                        ShipmentErrorCode.NOT_AWAITING_PICKING,
                        "Picking already started for Shipment: " + shipment.id());
            }
            pickingWorkStore.delete(work);
        });
        shipmentStore.save(shipment);
        shipmentRecordStore.save(ShipmentRecord.withReason(
                shipment.id(), ShipmentRecordType.UNRELEASED, command.userId(), command.reason()));
        shipmentUnreleasedPublisher.publish(new ShipmentUnreleased(
                shipment.id(), shipment.stockOperationId(), shipment.orderId(), waveId, command.unreleasedAt()));
        return true;
    }
}
