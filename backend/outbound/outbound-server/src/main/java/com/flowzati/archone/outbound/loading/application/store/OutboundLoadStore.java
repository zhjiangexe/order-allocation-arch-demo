package com.flowzati.archone.outbound.loading.application.store;

import com.flowzati.archone.outbound.loading.domain.aggregate.OutboundLoad;
import java.util.Optional;
import java.util.UUID;

public interface OutboundLoadStore {

    /** 新開的一班車；同一個 ID 已經存在時失敗。 */
    void create(OutboundLoad load);

    /** 更新門口、時間、狀態與載走的出貨單；要先鎖住這班車。 */
    void save(OutboundLoad load);

    /** 不屬於這座倉庫的班車視為不存在。 */
    Optional<OutboundLoad> findById(UUID facilityId, UUID loadId);

    /** 鎖住這班車，直到交易結束；改門口、加入與移出一次只處理一個。 */
    Optional<OutboundLoad> findByIdForUpdate(UUID facilityId, UUID loadId);

    /** 這張出貨單在哪班車上。 */
    Optional<OutboundLoad> findByShipmentId(UUID shipmentId);

    /**
     * 同 {@link #findByShipmentId}，並且到交易結束前，這班車不能換門口、這張單也不能移出。
     *
     * <p>不擋別人同時讀，所以很多人可以同時掃同一班車的箱子。
     */
    Optional<OutboundLoad> findByShipmentIdForShare(UUID shipmentId);
}
