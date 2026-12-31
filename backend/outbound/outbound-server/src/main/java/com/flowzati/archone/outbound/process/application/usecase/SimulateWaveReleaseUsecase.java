package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.outbound.process.application.invocation.SimulateWaveReleaseCommand;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentStore;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.wave.application.invocation.ReleaseWaveCommand;
import com.flowzati.archone.outbound.wave.application.usecase.ReleaseWaveUsecase;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 模擬作業的前半段：每次放行一張出貨單，各自成為一個波次，操作的人是系統。放行後要等 Inventory 決定儲位，才能開始揀貨。 */
@Service
public class SimulateWaveReleaseUsecase {

    private final ShipmentStore shipmentStore;
    private final ReleaseWaveUsecase releaseWaveUsecase;

    public SimulateWaveReleaseUsecase(ShipmentStore shipmentStore, ReleaseWaveUsecase releaseWaveUsecase) {
        this.shipmentStore = shipmentStore;
        this.releaseWaveUsecase = releaseWaveUsecase;
    }

    /** @return 是否由這次呼叫放行；已取消或已由其他 instance 處理時為 {@code false} */
    @Transactional
    public boolean handle(SimulateWaveReleaseCommand command) {
        Shipment shipment = shipmentStore
                .findById(command.shipmentId())
                .orElseThrow(() -> new IllegalStateException("Shipment not found: " + command.shipmentId()));
        if (!shipment.isReleasable()) {
            return false;
        }
        releaseWaveUsecase.handle(new ReleaseWaveCommand(
                IdGenerator.nextId(),
                shipment.facilityId(),
                null,
                null,
                List.of(shipment.id()),
                command.processedAt(),
                null));
        return true;
    }
}
