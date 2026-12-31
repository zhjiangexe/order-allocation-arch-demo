package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadStore;
import com.flowzati.archone.outbound.loading.domain.aggregate.OutboundLoad;
import com.flowzati.archone.outbound.packing.application.store.CartonRecordStore;
import com.flowzati.archone.outbound.packing.application.store.CartonStore;
import com.flowzati.archone.outbound.packing.application.store.PackingWorkStore;
import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.process.application.enums.CartonStagingErrorCode;
import com.flowzati.archone.outbound.process.application.invocation.StageCartonCommand;
import com.flowzati.archone.outbound.process.application.result.CartonStagingView;
import com.flowzati.archone.outbound.process.application.service.CartonStagingService;
import com.flowzati.archone.outbound.process.application.service.CartonStagingService.StageableCarton;
import com.flowzati.archone.outbound.shipment.application.invocation.StageShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.usecase.StageShipmentUsecase;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 集貨：把一箱放到這班車的門口。整張單的箱子都到這個門口時，出貨單變成已集貨。
 *
 * <p>門口必須是這班車現在的門口。已經在這個門口的箱子再掃一次不會多一筆紀錄。
 */
@Service
public class StageCartonUsecase {

    private final CartonStagingService cartonStagingService;
    private final PackingWorkStore packingWorkStore;
    private final OutboundLoadStore outboundLoadStore;
    private final CartonStore cartonStore;
    private final CartonRecordStore cartonRecordStore;
    private final StageShipmentUsecase stageShipmentUsecase;

    public StageCartonUsecase(
            CartonStagingService cartonStagingService,
            PackingWorkStore packingWorkStore,
            OutboundLoadStore outboundLoadStore,
            CartonStore cartonStore,
            CartonRecordStore cartonRecordStore,
            StageShipmentUsecase stageShipmentUsecase) {
        this.cartonStagingService = cartonStagingService;
        this.packingWorkStore = packingWorkStore;
        this.outboundLoadStore = outboundLoadStore;
        this.cartonStore = cartonStore;
        this.cartonRecordStore = cartonRecordStore;
        this.stageShipmentUsecase = stageShipmentUsecase;
    }

    @Transactional
    public CartonStagingView handle(StageCartonCommand command) {
        UUID shipmentId = cartonStagingService.requireShipmentId(command.cartonNo());
        // 同一張單的箱子一次處理一個：兩個人同時掃最後兩箱時，後到的那一個才看得到整張單已經到齊。
        packingWorkStore.lockByShipmentId(shipmentId);
        StageableCarton stageable = cartonStagingService.requireStageable(
                shipmentId, command.cartonNo(), command.facilityId(), command.owners());
        OutboundLoad load = outboundLoadStore
                .findByShipmentIdForShare(shipmentId)
                .orElseThrow(() -> cartonStagingService.notOnLoad(command.cartonNo()));
        UUID dockDoorId = load.details().dockDoorId();
        if (!dockDoorId.equals(command.scannedDockDoorId())) {
            throw new ApplicationConflictException(
                    CartonStagingErrorCode.WRONG_DOCK_DOOR,
                    "Scanned dock door is not where the load is: " + command.cartonNo());
        }
        Carton carton = stageable.carton();
        UUID dockDoorIdBefore = carton.dockDoorId();
        if (carton.stageAt(dockDoorId)) {
            cartonStore.saveAll(List.of(carton));
            cartonRecordStore.saveAll(List.of(carton.stagedRecord(dockDoorIdBefore, command.userId())));
        }
        CartonStagingView view = CartonStagingView.from(stageable.shipment(), load, stageable.packedCartons(), carton);
        if (view.allAtDoor()) {
            stageShipmentUsecase.handle(new StageShipmentCommand(shipmentId, command.stagedAt(), command.userId()));
        }
        return view;
    }
}
