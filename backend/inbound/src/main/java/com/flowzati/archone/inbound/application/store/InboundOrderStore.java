package com.flowzati.archone.inbound.application.store;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InboundOrderStore {

    void save(InboundOrder order);

    Optional<InboundOrder> findById(UUID inboundOrderId);

    /** 鎖住這張入庫單直到交易結束；同一張單的兩台車同時作業時依序處理，不會互相覆蓋。 */
    Optional<InboundOrder> findByIdForUpdate(UUID inboundOrderId);

    /** 是否已有任何入庫單使用這個到倉編號。 */
    boolean existsArrival(UUID arrivalId);

    /** 是否已有任何入庫單使用這個上架紀錄編號。 */
    boolean existsPutaway(UUID putawayId);

    /** 只回傳單號：先讀整張單再鎖，會拿到鎖定前的舊內容。 */
    Optional<UUID> findIdByPutawayId(UUID putawayId);

    /** 庫存更新中，而且在指定時間以前就開始等的上架紀錄，由舊到新。 */
    List<UUID> findPutawayIdsUpdatingStockSince(Instant startedAtOrBefore);

    boolean existsByExternalOrderNo(UUID ownerId, String externalOrderNo);

    /**
     * 依建立時間由新到舊。
     *
     * @param externalOrderNo 貨主單號；{@code null} 表示不限
     */
    List<InboundOrder> findRecent(AccessibleOwners owners, String externalOrderNo, int limit);
}
