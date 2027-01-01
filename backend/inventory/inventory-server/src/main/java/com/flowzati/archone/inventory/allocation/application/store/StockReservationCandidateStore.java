package com.flowzati.archone.inventory.allocation.application.store;

import com.flowzati.archone.inventory.allocation.application.state.OwnerFacility;
import com.flowzati.archone.inventory.allocation.application.state.ReservationQueueKey;
import com.flowzati.archone.inventory.allocation.application.state.StockOperationPredecessor;
import com.flowzati.archone.inventory.allocation.domain.enums.AllocationSequencePolicy;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockOperationDemand;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** 等待配貨的佇列。能拿哪一批貨依當天的日期判斷，因此每個查詢都要帶 {@code today}。 */
public interface StockReservationCandidateStore {

    Optional<StockOperationDemand> findDemand(UUID stockOperationId, LocalDate today);

    Optional<StockOperationDemand> findNext(
            ReservationQueueKey queueKey, AllocationSequencePolicy policy, LocalDate today);

    /** 排最前面、而且這個商品收得下效期早於 {@code expiryDate} 的貨的那一張；前面的單不收那些貨。 */
    Optional<StockOperationDemand> findNextAcceptingOlderThan(
            ReservationQueueKey queueKey, AllocationSequencePolicy policy, LocalDate today, LocalDate expiryDate);

    /** 排在前面、而且會和這張單搶同一批貨的單。前面的單要求比較新鮮時，這張單還可以拿它不收的貨，不算在內。 */
    Optional<StockOperationPredecessor> findPredecessor(
            StockOperationDemand demand, AllocationSequencePolicy policy, LocalDate today);

    /**
     * 已保留、還沒指定儲位，而且這個商品要求的效期不早於 {@code earliestExpiry} 的單裡面，排最後面的那一張。
     * 貨不夠給全部的單時先退回它。
     */
    Optional<UUID> findLastReserved(
            ReservationQueueKey queueKey, AllocationSequencePolicy policy, LocalDate today, LocalDate earliestExpiry);

    /** 有已保留、還沒指定儲位的單的貨主與倉庫。 */
    List<OwnerFacility> findOwnerFacilitiesWithReservations();

    /** 排在前面的單要的每個共同商品，最早從哪一天的效期開始收；這張單只能拿更早到期的。 */
    Map<String, LocalDate> findExpiryLimits(
            StockOperationDemand demand, AllocationSequencePolicy policy, LocalDate today);
}
