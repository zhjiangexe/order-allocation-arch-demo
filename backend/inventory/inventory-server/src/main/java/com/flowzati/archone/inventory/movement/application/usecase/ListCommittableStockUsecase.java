package com.flowzati.archone.inventory.movement.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.movement.application.result.CommittableStockView;
import com.flowzati.archone.inventory.movement.application.store.CommittableStockStore;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** 某貨主在一座倉庫裡，每個商品已保留與還能答應的數量。 */
@Service
public class ListCommittableStockUsecase {

    private final CommittableStockStore committableStockStore;
    private final BusinessClock clock;

    public ListCommittableStockUsecase(CommittableStockStore committableStockStore, BusinessClock clock) {
        this.committableStockStore = committableStockStore;
        this.clock = clock;
    }

    public List<CommittableStockView> list(UUID ownerId, UUID facilityId) {
        return committableStockStore.findInFacility(ownerId, facilityId, clock.today());
    }
}
