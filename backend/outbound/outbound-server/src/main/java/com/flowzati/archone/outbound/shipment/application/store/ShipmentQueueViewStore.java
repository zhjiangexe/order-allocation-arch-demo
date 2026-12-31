package com.flowzati.archone.outbound.shipment.application.store;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.outbound.shipment.application.result.ReleaseQueueEntry;
import java.util.List;
import java.util.UUID;

/** 派工畫面用的清單；只讀。 */
public interface ShipmentQueueViewStore {

    /**
     * 依排隊順序：調到最前面的先（先調的在前），再依優先級高到低、出貨期限、建立時間。
     *
     * @param limit 最多回傳幾張
     */
    List<ReleaseQueueEntry> findReleaseQueue(UUID facilityId, AccessibleOwners owners, int limit);
}
