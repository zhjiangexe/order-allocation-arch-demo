package com.flowzati.archone.outbound.process.application.store;

import com.flowzati.archone.outbound.process.application.result.HandoverManifestView;
import com.flowzati.archone.outbound.process.application.result.OutboundLoadView;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 班車清單的查詢：班車、出貨單與箱子一起讀。 */
public interface OutboundLoadViewStore {

    /** 依預計離開時間排序，最多 {@code limit} 班。 */
    List<OutboundLoadView> findByFacility(UUID facilityId, int limit);

    /** 這班車上每張單在車上的箱子；不屬於這座倉庫的班車視為不存在。還沒停止加箱時，內容是目前上車的部分。 */
    Optional<HandoverManifestView> findManifest(UUID facilityId, UUID loadId);
}
