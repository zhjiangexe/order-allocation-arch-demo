package com.flowzati.archone.outbound.process.application.store;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.Optional;
import java.util.UUID;

/** 人員領取揀貨工作用的佇列：已放行、儲位已決定、還沒有人開始揀的出貨單，以及缺貨停下來、已經補到貨的出貨單。 */
public interface PickingQueueStore {

    /**
     * 同一個人同時送出好幾次「開始」或「接手」時，在這個交易結束前一次只處理一個。
     *
     * @param pickerId 沒有登入功能的部署為 {@code null}，這時不排隊
     */
    void serializeClaimsOf(UUID pickerId);

    /**
     * 這個人手上還沒揀完的工作。
     *
     * @param pickerId 沒有登入功能的部署為 {@code null}，這時回傳這座倉庫裡沒有記錄揀貨人、還沒揀完的工作中最早開始的一張
     */
    Optional<UUID> findUnfinishedWorkId(UUID pickerId, UUID facilityId);

    /**
     * 這個人揀到一半被取消、還沒有人回報找到貨的工作中最近的一張：貨可能還在這個人手上。
     *
     * @param pickerId 沒有登入功能的部署為 {@code null}，這時回傳這座倉庫裡沒有記錄揀貨人的工作
     */
    Optional<UUID> findStoppedWorkId(UUID pickerId, UUID facilityId);

    /**
     * 鎖住並回傳佇列的下一張工作：調到最前面的優先，再依優先度、出貨期限與建立時間，與派工畫面的順序相同。
     *
     * <p>別的交易正在領取的工作會跳過，所以兩個人不會領到同一張。
     */
    Optional<UUID> lockNextAvailableWorkId(UUID facilityId, AccessibleOwners owners);
}
