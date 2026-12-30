package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.picking.application.store.PickingWorkStore;
import com.flowzati.archone.outbound.process.application.invocation.SimulatePickingToHandoverCommand;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;

/** 模擬作業的後半段：找出儲位已決定、還沒開始揀的工作，逐張做到交給物流商。 */
public class ProcessOpenPickingWorksInteractor {

    private static final Logger log = LoggerFactory.getLogger(ProcessOpenPickingWorksInteractor.class);

    private final PickingWorkStore pickingWorkStore;
    private final SimulatePickingToHandoverUsecase simulatePickingToHandover;
    private final BusinessClock appClock;
    private final int batchLimit;

    public ProcessOpenPickingWorksInteractor(
            PickingWorkStore pickingWorkStore,
            SimulatePickingToHandoverUsecase simulatePickingToHandover,
            BusinessClock appClock,
            int batchLimit) {
        if (batchLimit <= 0) {
            throw new IllegalArgumentException("Picking simulation batch limit must be positive");
        }
        this.pickingWorkStore = pickingWorkStore;
        this.simulatePickingToHandover = simulatePickingToHandover;
        this.appClock = appClock;
        this.batchLimit = batchLimit;
    }

    public void execute() {
        Instant processedAt = appClock.instant();
        for (UUID shipmentId : pickingWorkStore.findShipmentIdsWithOpenWork(batchLimit)) {
            processOne(shipmentId, processedAt);
        }
    }

    private void processOne(UUID shipmentId, Instant processedAt) {
        try {
            simulatePickingToHandover.handle(new SimulatePickingToHandoverCommand(shipmentId, processedAt));
        } catch (OptimisticLockingFailureException exception) {
            log.atDebug()
                    .addKeyValue("shipmentId", shipmentId)
                    .setCause(exception)
                    .log("Simulated picking conflicted; deferred until the next scan");
        } catch (RuntimeException exception) {
            log.atError()
                    .addKeyValue("shipmentId", shipmentId)
                    .setCause(exception)
                    .log("Simulated picking failed");
        }
    }
}
