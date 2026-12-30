package com.flowzati.archone.inventory.allocation.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.allocation.application.invocation.ReserveNextStockOperationCommand;
import com.flowzati.archone.inventory.allocation.application.state.ReservationQueueKey;
import com.flowzati.archone.inventory.allocation.application.store.StockReservationBacklogStore;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Periodic paged sweep over confirmed operation queues. */
@Service
public class StockOperationBacklogInteractor {

    private static final Logger log = LoggerFactory.getLogger(StockOperationBacklogInteractor.class);

    private final StockReservationBacklogStore reservationBacklogStore;
    private final ReserveNextStockOperationUsecase reserveNextStockOperationUsecase;
    private final BusinessClock appClock;
    private static final int PAGE_SIZE = 200;

    public StockOperationBacklogInteractor(
            StockReservationBacklogStore reservationBacklogStore,
            ReserveNextStockOperationUsecase reserveNextStockOperationUsecase,
            BusinessClock appClock) {
        this.reservationBacklogStore = reservationBacklogStore;
        this.reserveNextStockOperationUsecase = reserveNextStockOperationUsecase;
        this.appClock = appClock;
    }

    public void execute() {
        ReservationQueueKey cursor = null;
        var today = appClock.today();
        while (true) {
            List<ReservationQueueKey> queueKeys =
                    reservationBacklogStore.findQueueKeysWithAvailableStock(today, PAGE_SIZE, cursor);
            if (queueKeys.isEmpty()) {
                return;
            }
            reserveInFairRounds(queueKeys);
            // Keyset pagination remains valid even when successful queues disappear.
            cursor = queueKeys.getLast();
        }
    }

    private void reserveInFairRounds(List<ReservationQueueKey> initialQueueKeys) {
        List<ReservationQueueKey> activeQueueKeys = initialQueueKeys;
        while (!activeQueueKeys.isEmpty()) {
            List<ReservationQueueKey> nextRound = new ArrayList<>(activeQueueKeys.size());
            for (ReservationQueueKey queueKey : activeQueueKeys) {
                if (tryReserve(queueKey)) {
                    nextRound.add(queueKey);
                }
            }
            activeQueueKeys = nextRound;
        }
    }

    private boolean tryReserve(ReservationQueueKey queueKey) {
        try {
            return reserveNextStockOperationUsecase.execute(new ReserveNextStockOperationCommand(queueKey));
        } catch (RuntimeException exception) {
            log.atError()
                    .addKeyValue("ownerId", queueKey.ownerId())
                    .addKeyValue("facilityId", queueKey.facilityId())
                    .addKeyValue("sku", queueKey.skuCode())
                    .setCause(exception)
                    .log("Pending operation reservation failed; deferred until the next run");
            return false;
        }
    }
}
