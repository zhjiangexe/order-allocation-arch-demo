package com.flowzati.archone.inventory.movement.application.usecase;

import com.flowzati.archone.inventory.movement.application.invocation.RejectStockCountCommand;
import com.flowzati.archone.inventory.movement.application.result.OpenRecount;
import com.flowzati.archone.inventory.movement.application.service.StockRecountService;
import com.flowzati.archone.inventory.movement.application.store.StockRecountStore;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockCount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 不接受數到的結果，要求重數；庫存不變，那一格繼續停用。 */
@Service
public class RejectStockCountUsecase {

    private final StockRecountService stockRecountService;
    private final StockRecountStore stockRecountStore;

    public RejectStockCountUsecase(StockRecountService stockRecountService, StockRecountStore stockRecountStore) {
        this.stockRecountService = stockRecountService;
        this.stockRecountStore = stockRecountStore;
    }

    @Transactional
    public StockCount reject(RejectStockCountCommand command) {
        OpenRecount recount = stockRecountService.lock(command.recountId(), command.owners());
        StockCount rejected = stockRecountService
                .awaiting(recount, command.countId())
                .reject(command.rejectedAt(), command.userId(), command.reason());
        stockRecountStore.saveCount(rejected);
        return rejected;
    }
}
