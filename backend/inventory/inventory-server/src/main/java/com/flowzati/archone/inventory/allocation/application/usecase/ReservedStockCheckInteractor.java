package com.flowzati.archone.inventory.allocation.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.allocation.application.invocation.ReturnShortReservationCommand;
import com.flowzati.archone.inventory.allocation.application.state.OwnerFacility;
import com.flowzati.archone.inventory.allocation.application.state.ReservationQueueKey;
import com.flowzati.archone.inventory.allocation.application.store.StockReservationCandidateStore;
import com.flowzati.archone.inventory.movement.application.store.CommittableStockStore;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 檢查全部已保留、還沒放行的單：換了一天以後，貨是不是還夠新鮮、還夠數量。 */
@Service
public class ReservedStockCheckInteractor {

    private static final Logger log = LoggerFactory.getLogger(ReservedStockCheckInteractor.class);

    private final StockReservationCandidateStore stockReservationCandidateStore;
    private final CommittableStockStore committableStockStore;
    private final ReturnShortReservationUsecase returnShortReservationUsecase;
    private final BusinessClock clock;

    public ReservedStockCheckInteractor(
            StockReservationCandidateStore stockReservationCandidateStore,
            CommittableStockStore committableStockStore,
            ReturnShortReservationUsecase returnShortReservationUsecase,
            BusinessClock clock) {
        this.stockReservationCandidateStore = stockReservationCandidateStore;
        this.committableStockStore = committableStockStore;
        this.returnShortReservationUsecase = returnShortReservationUsecase;
        this.clock = clock;
    }

    public void execute() {
        LocalDate today = clock.today();
        for (OwnerFacility place : stockReservationCandidateStore.findOwnerFacilitiesWithReservations()) {
            committableStockStore
                    .findAll(place.ownerId(), place.facilityId(), today)
                    .forEach((skuCode, stock) -> {
                        if (stock.shortFrom().isPresent()) {
                            returnUntilEnough(new ReservationQueueKey(place.ownerId(), place.facilityId(), skuCode));
                        }
                    });
        }
    }

    private void returnUntilEnough(ReservationQueueKey queueKey) {
        try {
            boolean returned;
            do {
                returned = returnShortReservationUsecase.execute(new ReturnShortReservationCommand(queueKey));
            } while (returned);
        } catch (RuntimeException exception) {
            log.atError()
                    .addKeyValue("ownerId", queueKey.ownerId())
                    .addKeyValue("facilityId", queueKey.facilityId())
                    .addKeyValue("sku", queueKey.skuCode())
                    .setCause(exception)
                    .log("Reserved stock check failed; deferred until the next run");
        }
    }
}
