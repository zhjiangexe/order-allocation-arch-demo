package com.flowzati.archone.inventory.allocation.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.allocation.application.invocation.ReturnShortReservationCommand;
import com.flowzati.archone.inventory.allocation.application.service.StockAssignmentService;
import com.flowzati.archone.inventory.allocation.application.state.ReservationQueueKey;
import com.flowzati.archone.inventory.allocation.application.store.OwnerAllocationPolicyStore;
import com.flowzati.archone.inventory.allocation.application.store.StockReservationCandidateStore;
import com.flowzati.archone.inventory.movement.application.store.CommittableStockStore;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 保留時只答應數量，放著等放行的期間貨可能過期或變得不夠新鮮。不夠給全部的單時，把排最後面的那一張退回等待，前面的單不受影響。
 *
 * <p>還夠的時候什麼都不用做：從哪一批拿，放行時才決定。
 */
@Service
public class ReturnShortReservationUsecase {

    private final CommittableStockStore committableStockStore;
    private final OwnerAllocationPolicyStore ownerAllocationPolicyStore;
    private final StockReservationCandidateStore stockReservationCandidateStore;
    private final StockAssignmentService stockAssignmentService;
    private final BusinessClock clock;

    public ReturnShortReservationUsecase(
            CommittableStockStore committableStockStore,
            OwnerAllocationPolicyStore ownerAllocationPolicyStore,
            StockReservationCandidateStore stockReservationCandidateStore,
            StockAssignmentService stockAssignmentService,
            BusinessClock clock) {
        this.committableStockStore = committableStockStore;
        this.ownerAllocationPolicyStore = ownerAllocationPolicyStore;
        this.stockReservationCandidateStore = stockReservationCandidateStore;
        this.stockAssignmentService = stockAssignmentService;
        this.clock = clock;
    }

    /** @return 是否退回了一張；呼叫端重複執行到 {@code false} 為止 */
    @Transactional
    public boolean execute(ReturnShortReservationCommand command) {
        ReservationQueueKey queueKey = command.queueKey();
        LocalDate today = clock.today();
        // 這裡先不鎖庫存：要先鎖單再鎖庫存，順序才和放行相同。鎖住以後會重算一次。
        Optional<UUID> lastReserved = Optional.ofNullable(committableStockStore
                        .findAll(queueKey.ownerId(), queueKey.facilityId(), today)
                        .get(queueKey.skuCode()))
                .flatMap(stock -> stock.shortFrom())
                .flatMap(earliestExpiry -> stockReservationCandidateStore.findLastReserved(
                        queueKey, ownerAllocationPolicyStore.find(queueKey.ownerId()), today, earliestExpiry));
        return lastReserved.isPresent()
                && stockAssignmentService.loseReservationIfShort(lastReserved.orElseThrow(), today, clock.instant());
    }
}
