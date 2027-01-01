package com.flowzati.archone.outbound.process.application.service;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.process.application.enums.PutbackProcessErrorCode;
import com.flowzati.archone.outbound.putback.application.store.PutbackRecordStore;
import com.flowzati.archone.outbound.putback.application.store.PutbackWorkStore;
import com.flowzati.archone.outbound.putback.domain.aggregate.PutbackWork;
import com.flowzati.archone.outbound.putback.domain.valueobject.PutbackRecord;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentRecordStore;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentRecordType;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentRecord;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** 放回的每個動作共用的步驟：鎖住工作並檢查權限、認出重送，以及存下進度與紀錄。 */
@Service
public class PutbackService {

    private final PutbackWorkStore putbackWorkStore;
    private final PutbackRecordStore putbackRecordStore;
    private final ShipmentStore shipmentStore;
    private final ShipmentRecordStore shipmentRecordStore;

    public PutbackService(
            PutbackWorkStore putbackWorkStore,
            PutbackRecordStore putbackRecordStore,
            ShipmentStore shipmentStore,
            ShipmentRecordStore shipmentRecordStore) {
        this.putbackWorkStore = putbackWorkStore;
        this.putbackRecordStore = putbackRecordStore;
        this.shipmentStore = shipmentStore;
        this.shipmentRecordStore = shipmentRecordStore;
    }

    /** 鎖住這張工作，直到交易結束。 */
    public LockedPutbackWork lock(UUID putbackWorkId, AccessibleOwners owners) {
        PutbackWork work = putbackWorkStore
                .findByIdForUpdate(putbackWorkId)
                .orElseThrow(() -> new NotFoundException(
                        PutbackProcessErrorCode.PUTBACK_WORK_NOT_FOUND, "Putback work not found: " + putbackWorkId));
        Shipment shipment = shipmentStore
                .findById(work.shipmentId())
                .orElseThrow(() -> new IllegalStateException("Shipment not found: " + work.shipmentId()));
        owners.requireAccess(shipment.ownerId());
        return new LockedPutbackWork(work, shipment);
    }

    /** 這個編號已經記過同樣的內容；編號相同但內容不同時拒絕。 */
    public boolean isRecorded(PutbackRecord requested) {
        return putbackRecordStore
                .findById(requested.id())
                .map(recorded -> {
                    if (!recorded.hasSameContent(requested)) {
                        throw new ApplicationConflictException(
                                PutbackProcessErrorCode.REQUEST_CONFLICT,
                                "Putback record ID is already used for a different request: " + requested.id());
                    }
                    return true;
                })
                .orElse(false);
    }

    /** 存下一次放回或放不回去；整張單處理完時，出貨單的紀錄也記一筆。 */
    public void save(PutbackWork work, PutbackRecord putbackRecord) {
        putbackWorkStore.save(work);
        putbackRecordStore.save(putbackRecord);
        if (work.isCompleted()) {
            shipmentRecordStore.save(
                    ShipmentRecord.by(work.shipmentId(), ShipmentRecordType.GOODS_PUT_BACK, putbackRecord.userId()));
        }
    }

    public record LockedPutbackWork(PutbackWork work, Shipment shipment) {}
}
