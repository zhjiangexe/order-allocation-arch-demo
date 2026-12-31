package com.flowzati.archone.outbound.shipment.application.usecase;

import com.flowzati.archone.outbound.shipment.application.invocation.ListReleaseQueueQuery;
import com.flowzati.archone.outbound.shipment.application.result.ReleaseQueueEntry;
import com.flowzati.archone.outbound.shipment.application.store.ShipmentQueueViewStore;
import java.util.List;
import org.springframework.stereotype.Service;

/** 「出貨」頁的清單：待放行、等待補貨、已放行、正在揀、等待包裝與正在包裝的出貨單，以及已經包好但還沒排進班車的，依排隊順序。 */
@Service
public class ListReleaseQueueUsecase {

    /** 一次最多列出的張數；超過時畫面只會看到排在前面的。 */
    private static final int LIMIT = 500;

    private final ShipmentQueueViewStore shipmentQueueViewStore;

    public ListReleaseQueueUsecase(ShipmentQueueViewStore shipmentQueueViewStore) {
        this.shipmentQueueViewStore = shipmentQueueViewStore;
    }

    public List<ReleaseQueueEntry> list(ListReleaseQueueQuery query) {
        return shipmentQueueViewStore.findReleaseQueue(query.facilityId(), query.owners(), LIMIT);
    }
}
