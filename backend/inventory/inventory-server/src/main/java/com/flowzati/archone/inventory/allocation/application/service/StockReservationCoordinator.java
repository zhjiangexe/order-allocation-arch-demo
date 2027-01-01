package com.flowzati.archone.inventory.allocation.application.service;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.allocation.application.state.ReservationQueueKey;
import com.flowzati.archone.inventory.allocation.application.state.StockOperationPredecessor;
import com.flowzati.archone.inventory.allocation.application.store.OwnerAllocationPolicyStore;
import com.flowzati.archone.inventory.allocation.application.store.StockReservationCandidateStore;
import com.flowzati.archone.inventory.allocation.domain.enums.AllocationSequencePolicy;
import com.flowzati.archone.inventory.allocation.domain.valueobject.SkuQuantities;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockOperationDemand;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 共用的保留流程：選取需求、檢查順位，數量足夠就保留整張單。
 * 指定需求與補貨喚醒共用相同邏輯；每次最多成功保留一張 StockOperation。
 */
@Component
public class StockReservationCoordinator {
    private static final Logger log = LoggerFactory.getLogger(StockReservationCoordinator.class);

    private final StockReservationCandidateStore reservationCandidateStore;
    private final OwnerAllocationPolicyStore ownerAllocationPolicyStore;
    private final StockReservationService stockReservationService;
    private final BusinessClock clock;

    public StockReservationCoordinator(
            StockReservationCandidateStore reservationCandidateStore,
            OwnerAllocationPolicyStore ownerAllocationPolicyStore,
            StockReservationService stockReservationService,
            BusinessClock clock) {
        this.reservationCandidateStore = reservationCandidateStore;
        this.ownerAllocationPolicyStore = ownerAllocationPolicyStore;
        this.stockReservationService = stockReservationService;
        this.clock = clock;
    }

    /**
     * 嘗試保留指定需求；沒有等待中的需求、被前序需求阻擋或庫存不足時回傳 {@code false}。
     */
    public boolean tryReserve(UUID stockOperationId) {
        // 初次配貨只選指定 Operation；補貨喚醒則走 tryReserveNext。
        Optional<StockOperationDemand> demand = reservationCandidateStore.findDemand(stockOperationId, clock.today());
        // 沒有可配需求就略過，包含不存在、已處理或不符合配貨條件的 Operation。
        if (demand.isEmpty()) {
            return false;
        }
        StockOperationDemand selectedDemand = demand.orElseThrow();
        // 依貨主設定判斷順位；保留時不再重新排序。
        AllocationSequencePolicy policy = ownerAllocationPolicyStore.find(selectedDemand.ownerId());
        return reserveIfEligible(selectedDemand, policy);
    }

    /**
     * 從指定「貨主＋倉庫＋SKU」佇列選一張需求；是否繼續下一張由呼叫端決定。
     */
    public boolean tryReserveNext(ReservationQueueKey queueKey) {
        // 先選隊首，再依同一策略檢查前序需求；沒有候選時，不查前序需求。
        AllocationSequencePolicy policy = ownerAllocationPolicyStore.find(queueKey.ownerId());
        LocalDate today = clock.today();
        Optional<StockOperationDemand> demand = reservationCandidateStore.findNext(queueKey, policy, today);
        while (demand.isPresent()) {
            if (reserveIfEligible(demand.orElseThrow(), policy)) {
                return true;
            }
            // 隊首可能只是要求比較新鮮；它不收的貨，讓排在後面、收得下的單試試看。每次都往更早的效期找，所以會停。
            demand = reservationCandidateStore.findNextAcceptingOlderThan(
                    queueKey, policy, today, demand.orElseThrow().earliestExpiryOf(queueKey.skuCode()));
        }
        return false;
    }

    /**
     * 兩種入口共用的單張保留流程。
     */
    private boolean reserveIfEligible(StockOperationDemand demand, AllocationSequencePolicy policy) {
        // 先檢查順位，避免替被阻擋的需求鎖庫存。
        Optional<StockOperationPredecessor> predecessor =
                reservationCandidateStore.findPredecessor(demand, policy, clock.today());
        if (predecessor.isPresent()) {
            log.atDebug()
                    .addKeyValue("stockOperationId", demand.stockOperationId())
                    .addKeyValue("predecessor", predecessor.orElseThrow())
                    .log("Reservation blocked by earlier operation");
            // 優先需求即使缺貨，後單也不能因為需求量較小而先取用共享庫存。
            return false;
        }
        SkuQuantities missing = stockReservationService.reserve(
                demand, reservationCandidateStore.findExpiryLimits(demand, policy, clock.today()));
        if (!missing.isEmpty()) {
            log.atDebug()
                    .addKeyValue("stockOperationId", demand.stockOperationId())
                    .addKeyValue("missingQuantities", missing.asMap())
                    .log("Reservation deferred due to insufficient stock");
            // SHIP_COMPLETE 缺貨時不做部分保留，維持 CONFIRMED 等待喚醒。
            return false;
        }
        return true;
    }
}
