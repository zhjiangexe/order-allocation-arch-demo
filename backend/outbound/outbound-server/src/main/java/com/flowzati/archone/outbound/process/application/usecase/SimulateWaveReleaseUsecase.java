package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.outbound.process.application.invocation.SimulateWaveReleaseCommand;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentLine;
import com.flowzati.archone.outbound.wave.application.invocation.PlanWaveCommand;
import com.flowzati.archone.outbound.wave.application.invocation.ReleaseWaveCommand;
import com.flowzati.archone.outbound.wave.application.usecase.PlanWaveUsecase;
import com.flowzati.archone.outbound.wave.application.usecase.ReleaseWaveUsecase;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 模擬作業的前半段：一張出貨單一個波次，排好就放行。放行後要等 Inventory 決定儲位，才能開始揀貨。 */
@Service
public class SimulateWaveReleaseUsecase {

    private final ShipmentStore shipmentStore;
    private final PlanWaveUsecase planWaveUsecase;
    private final ReleaseWaveUsecase releaseWaveUsecase;

    public SimulateWaveReleaseUsecase(
            ShipmentStore shipmentStore, PlanWaveUsecase planWaveUsecase, ReleaseWaveUsecase releaseWaveUsecase) {
        this.shipmentStore = shipmentStore;
        this.planWaveUsecase = planWaveUsecase;
        this.releaseWaveUsecase = releaseWaveUsecase;
    }

    /** @return 是否由這次呼叫放行；已取消或已由其他 instance 處理時為 {@code false} */
    @Transactional
    public boolean handle(SimulateWaveReleaseCommand command) {
        Shipment shipment = shipmentStore
                .findById(command.shipmentId())
                .orElseThrow(() -> new IllegalStateException("Shipment not found: " + command.shipmentId()));
        if (shipment.status() != ShipmentStatus.CREATED) {
            return false;
        }
        UUID waveId = IdGenerator.nextId();
        planWaveUsecase.handle(new PlanWaveCommand(
                waveId,
                shipment.facilityId(),
                "SIMULATED",
                shipment.dispatchBy(),
                1,
                1,
                shipment.lines().size(),
                shipment.lines().stream().mapToInt(ShipmentLine::quantity).sum(),
                command.processedAt(),
                List.of(shipment.id())));
        releaseWaveUsecase.handle(new ReleaseWaveCommand(waveId, command.processedAt()));
        return true;
    }
}
