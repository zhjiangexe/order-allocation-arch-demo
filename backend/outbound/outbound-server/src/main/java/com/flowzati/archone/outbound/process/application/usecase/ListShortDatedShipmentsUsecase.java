package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.process.application.result.ShortDatedShipment;
import com.flowzati.archone.outbound.process.application.store.ShortDatedGoodsStore;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 列出一個貨主的出貨單裡，貨已經揀好但不夠新鮮、在等他決定的。呼叫端已確認使用者可以看這個貨主。 */
@Service
public class ListShortDatedShipmentsUsecase {

    private final ShortDatedGoodsStore shortDatedGoodsStore;
    private final BusinessClock clock;

    public ListShortDatedShipmentsUsecase(ShortDatedGoodsStore shortDatedGoodsStore, BusinessClock clock) {
        this.shortDatedGoodsStore = shortDatedGoodsStore;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ShortDatedShipment> list(UUID ownerId) {
        return shortDatedGoodsStore.findShipmentsAwaitingOwner(ownerId, clock.today());
    }
}
