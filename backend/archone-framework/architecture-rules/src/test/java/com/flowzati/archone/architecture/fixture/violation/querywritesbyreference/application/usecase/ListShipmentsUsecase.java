package com.flowzati.archone.architecture.fixture.violation.querywritesbyreference.application.usecase;

import com.flowzati.archone.architecture.fixture.violation.querywritesbyreference.application.store.ShipmentStore;
import java.util.List;

/** 查詢以 method reference 寫入：只看 method call 會漏掉。 */
public class ListShipmentsUsecase {
    private final ShipmentStore shipmentStore;

    public ListShipmentsUsecase(ShipmentStore shipmentStore) {
        this.shipmentStore = shipmentStore;
    }

    public List<String> list(List<String> shipmentIds) {
        shipmentIds.forEach(shipmentStore::save);
        return shipmentIds;
    }
}
