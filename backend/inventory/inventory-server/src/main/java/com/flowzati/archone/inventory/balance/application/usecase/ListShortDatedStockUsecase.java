package com.flowzati.archone.inventory.balance.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.balance.application.result.ShortDatedStockView;
import com.flowzati.archone.inventory.balance.application.store.ShortDatedStockViewStore;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 列出一個貨主已經低於、或 7 天內會低於商品設定的貨。只列出來：還可以給要求較低的單，系統不自己報廢。
 *
 * <p>每次查詢都用當天的日期算，所以永遠是最新的，不必每天另外產生一份。
 */
@Service
public class ListShortDatedStockUsecase {

    private static final int NOTICE_DAYS = 7;

    private final ShortDatedStockViewStore shortDatedStockViewStore;
    private final BusinessClock clock;

    public ListShortDatedStockUsecase(ShortDatedStockViewStore shortDatedStockViewStore, BusinessClock clock) {
        this.shortDatedStockViewStore = shortDatedStockViewStore;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ShortDatedStockView> list(UUID ownerId) {
        return shortDatedStockViewStore.findShortDatedOn(ownerId, clock.today().plusDays(NOTICE_DAYS));
    }
}
