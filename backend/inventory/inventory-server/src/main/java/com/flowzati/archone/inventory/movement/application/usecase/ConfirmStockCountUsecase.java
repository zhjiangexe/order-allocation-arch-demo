package com.flowzati.archone.inventory.movement.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationRuleViolationException;
import com.flowzati.archone.inventory.movement.application.enums.StockMovementErrorCode;
import com.flowzati.archone.inventory.movement.application.invocation.ConfirmStockCountCommand;
import com.flowzati.archone.inventory.movement.application.result.OpenRecount;
import com.flowzati.archone.inventory.movement.application.service.StockRecountService;
import com.flowzati.archone.inventory.movement.application.store.StockRecountStore;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockCount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 另一個人確認數到的結果，庫存才更正並解開。 */
@Service
public class ConfirmStockCountUsecase {

    private final StockRecountService stockRecountService;
    private final StockRecountStore stockRecountStore;

    public ConfirmStockCountUsecase(StockRecountService stockRecountService, StockRecountStore stockRecountStore) {
        this.stockRecountService = stockRecountService;
        this.stockRecountStore = stockRecountStore;
    }

    @Transactional
    public StockCount confirm(ConfirmStockCountCommand command) {
        OpenRecount recount = stockRecountService.lock(command.recountId(), command.owners());
        StockCount count = stockRecountService.awaiting(recount, command.countId());
        // 沒有登入功能的部署不知道是誰，只能要求多確認一次。
        if (command.userId() != null && command.userId().equals(count.countedBy())) {
            throw new ApplicationRuleViolationException(
                    StockMovementErrorCode.STOCK_COUNT_NEEDS_ANOTHER_PERSON,
                    "Someone else must confirm this stock count: " + count.countId());
        }
        StockCount confirmed = count.confirm(command.confirmedAt(), command.userId());
        stockRecountStore.saveCount(confirmed);
        stockRecountService.apply(recount, confirmed, command.userId(), command.confirmedAt());
        return confirmed;
    }
}
