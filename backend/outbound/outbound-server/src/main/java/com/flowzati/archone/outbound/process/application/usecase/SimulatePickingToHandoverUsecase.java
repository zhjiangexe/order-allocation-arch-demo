package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.outbound.picking.application.invocation.ConfirmPickCommand;
import com.flowzati.archone.outbound.picking.application.invocation.StartPickingWorkCommand;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.application.usecase.ConfirmPickUsecase;
import com.flowzati.archone.outbound.picking.application.usecase.StartPickingWorkUsecase;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.picking.domain.enums.PickingWorkStatus;
import com.flowzati.archone.outbound.process.application.invocation.CompletePackingCommand;
import com.flowzati.archone.outbound.process.application.invocation.PackCartonsCommand;
import com.flowzati.archone.outbound.process.application.invocation.SimulatePickingToHandoverCommand;
import com.flowzati.archone.outbound.process.application.invocation.StartPackingCommand;
import com.flowzati.archone.outbound.process.application.result.PackingView;
import com.flowzati.archone.outbound.shipment.application.invocation.HandOverShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.StageShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.usecase.HandOverShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.StageShipmentUsecase;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 模擬作業的後半段：把一張已有揀貨工作的出貨單揀完、裝成一箱、集貨並交給物流商。
 *
 * <p>串接正式的 use cases，讓模擬與真實操作共用相同的規則；整段在單一交易內提交，失敗時不會留下做一半的作業。
 */
@Service
public class SimulatePickingToHandoverUsecase {

    private static final Logger log = LoggerFactory.getLogger(SimulatePickingToHandoverUsecase.class);

    /** 模擬的箱子一律填這個重量，要求重量的物流商也能完成包裝。 */
    private static final int SIMULATED_CARTON_WEIGHT_GRAMS = 1_000;

    private final PickingWorkStore pickingWorkStore;
    private final StartPickingWorkUsecase startPickingWorkUsecase;
    private final ConfirmPickUsecase confirmPickUsecase;
    private final StartPackingUsecase startPackingUsecase;
    private final PackCartonsUsecase packCartonsUsecase;
    private final CompletePackingUsecase completePackingUsecase;
    private final StageShipmentUsecase stageShipmentUsecase;
    private final HandOverShipmentUsecase handOverShipmentUsecase;

    public SimulatePickingToHandoverUsecase(
            PickingWorkStore pickingWorkStore,
            StartPickingWorkUsecase startPickingWorkUsecase,
            ConfirmPickUsecase confirmPickUsecase,
            StartPackingUsecase startPackingUsecase,
            PackCartonsUsecase packCartonsUsecase,
            CompletePackingUsecase completePackingUsecase,
            StageShipmentUsecase stageShipmentUsecase,
            HandOverShipmentUsecase handOverShipmentUsecase) {
        this.pickingWorkStore = pickingWorkStore;
        this.startPickingWorkUsecase = startPickingWorkUsecase;
        this.confirmPickUsecase = confirmPickUsecase;
        this.startPackingUsecase = startPackingUsecase;
        this.packCartonsUsecase = packCartonsUsecase;
        this.completePackingUsecase = completePackingUsecase;
        this.stageShipmentUsecase = stageShipmentUsecase;
        this.handOverShipmentUsecase = handOverShipmentUsecase;
    }

    /** @return 是否由這次呼叫完成；已取消或已由其他 instance 處理時為 {@code false} */
    @Transactional
    public boolean handle(SimulatePickingToHandoverCommand command) {
        UUID shipmentId = command.shipmentId();
        PickingWork pickingWork = pickingWorkStore
                .findByShipmentId(shipmentId)
                .orElseThrow(() -> new IllegalStateException("PickingWork not found: " + shipmentId));
        if (pickingWork.status() != PickingWorkStatus.OPEN) {
            return false;
        }
        startPickingWorkUsecase.handle(new StartPickingWorkCommand(pickingWork.id(), null, command.processedAt()));
        pickingWork
                .pickTasks()
                .forEach(task -> confirmPickUsecase.handle(new ConfirmPickCommand(
                        task.id(),
                        null,
                        task.sourceLocationId(),
                        task.skuCode(),
                        task.requestedQuantity(),
                        true,
                        task.expiryDate(),
                        null,
                        null,
                        command.processedAt())));
        PackingView packing = startPackingUsecase.handle(
                new StartPackingCommand(shipmentId, AccessibleOwners.all(), null, command.processedAt()));
        // 出貨單編號當作建箱編號：同一張單重跑也只會有一箱。
        packCartonsUsecase.handle(new PackCartonsCommand(
                shipmentId,
                AccessibleOwners.all(),
                null,
                shipmentId,
                1,
                packing.lines().stream()
                        .map(line -> new PackCartonsCommand.Line(line.skuCode(), line.pickedQuantity()))
                        .toList(),
                null,
                SIMULATED_CARTON_WEIGHT_GRAMS,
                command.processedAt()));
        completePackingUsecase.handle(
                new CompletePackingCommand(shipmentId, AccessibleOwners.all(), null, command.processedAt()));
        stageShipmentUsecase.handle(new StageShipmentCommand(shipmentId, command.processedAt(), null));
        handOverShipmentUsecase.handle(new HandOverShipmentCommand(shipmentId, command.processedAt(), null));
        log.info("Outbound simulated warehouse operation completed: shipmentId={}", shipmentId);
        return true;
    }
}
