package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.outbound.dispatch.application.invocation.HandOverShipmentCommand;
import com.flowzati.archone.outbound.dispatch.application.invocation.PackShipmentCommand;
import com.flowzati.archone.outbound.dispatch.application.invocation.StageShipmentCommand;
import com.flowzati.archone.outbound.dispatch.application.usecase.HandOverShipmentUsecase;
import com.flowzati.archone.outbound.dispatch.application.usecase.PackShipmentUsecase;
import com.flowzati.archone.outbound.dispatch.application.usecase.StageShipmentUsecase;
import com.flowzati.archone.outbound.picking.application.invocation.ConfirmPickCommand;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.picking.application.usecase.ConfirmPickUsecase;
import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.picking.domain.enums.PickingWorkStatus;
import com.flowzati.archone.outbound.process.application.invocation.SimulatePickingToHandoverCommand;
import com.flowzati.archone.outbound.wave.application.invocation.CompleteWaveCommand;
import com.flowzati.archone.outbound.wave.application.usecase.CompleteWaveUsecase;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 模擬作業的後半段：把一張已有揀貨工作的出貨單揀完、包裝、集貨並交給物流商。
 *
 * <p>串接正式的 use cases，讓模擬與真實操作共用相同的規則；整段在單一交易內提交，失敗時不會留下做一半的作業。
 */
@Service
public class SimulatePickingToHandoverUsecase {

    private static final Logger log = LoggerFactory.getLogger(SimulatePickingToHandoverUsecase.class);

    private final PickingWorkStore pickingWorkStore;
    private final ConfirmPickUsecase confirmPickUsecase;
    private final CompleteWaveUsecase completeWaveUsecase;
    private final PackShipmentUsecase packShipmentUsecase;
    private final StageShipmentUsecase stageShipmentUsecase;
    private final HandOverShipmentUsecase handOverShipmentUsecase;

    public SimulatePickingToHandoverUsecase(
            PickingWorkStore pickingWorkStore,
            ConfirmPickUsecase confirmPickUsecase,
            CompleteWaveUsecase completeWaveUsecase,
            PackShipmentUsecase packShipmentUsecase,
            StageShipmentUsecase stageShipmentUsecase,
            HandOverShipmentUsecase handOverShipmentUsecase) {
        this.pickingWorkStore = pickingWorkStore;
        this.confirmPickUsecase = confirmPickUsecase;
        this.completeWaveUsecase = completeWaveUsecase;
        this.packShipmentUsecase = packShipmentUsecase;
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
        pickingWork
                .pickTasks()
                .forEach(task -> confirmPickUsecase.handle(
                        new ConfirmPickCommand(task.id(), task.requestedQuantity(), command.processedAt())));
        completeWaveUsecase.handle(new CompleteWaveCommand(pickingWork.waveId(), command.processedAt()));
        packShipmentUsecase.handle(new PackShipmentCommand(shipmentId, command.processedAt()));
        stageShipmentUsecase.handle(new StageShipmentCommand(shipmentId, command.processedAt()));
        handOverShipmentUsecase.handle(new HandOverShipmentCommand(shipmentId, command.processedAt()));
        log.info(
                "Outbound simulated warehouse operation completed: shipmentId={}, waveId={}",
                shipmentId,
                pickingWork.waveId());
        return true;
    }
}
