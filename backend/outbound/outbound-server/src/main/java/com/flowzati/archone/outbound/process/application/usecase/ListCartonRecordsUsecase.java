package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.packing.application.result.CartonRecordView;
import com.flowzati.archone.outbound.packing.application.store.CartonRecordStore;
import com.flowzati.archone.outbound.packing.application.store.CartonStore;
import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.process.application.enums.PackingProcessErrorCode;
import com.flowzati.archone.outbound.process.application.service.PackingService;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 一個箱子的異動紀錄：建箱、改物流單號或重量、移除、訂單取消。 */
@Service
public class ListCartonRecordsUsecase {

    private final PackingService packingService;
    private final CartonStore cartonStore;
    private final CartonRecordStore cartonRecordStore;

    public ListCartonRecordsUsecase(
            PackingService packingService, CartonStore cartonStore, CartonRecordStore cartonRecordStore) {
        this.packingService = packingService;
        this.cartonStore = cartonStore;
        this.cartonRecordStore = cartonRecordStore;
    }

    @Transactional(readOnly = true)
    public List<CartonRecordView> list(UUID cartonId, AccessibleOwners owners) {
        Carton carton = cartonStore
                .findById(cartonId)
                .orElseThrow(() -> new NotFoundException(
                        PackingProcessErrorCode.CARTON_NOT_FOUND, "Carton not found: " + cartonId));
        packingService.requireShipment(carton.shipmentId(), owners);
        return cartonRecordStore.findByCartonId(cartonId);
    }
}
