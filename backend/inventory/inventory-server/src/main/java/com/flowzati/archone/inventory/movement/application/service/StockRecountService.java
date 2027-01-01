package com.flowzati.archone.inventory.movement.application.service;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.ApplicationConflictException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.balance.application.event.StockAvailabilityIncreased;
import com.flowzati.archone.inventory.balance.application.port.StockAvailabilityIncreasedPublisher;
import com.flowzati.archone.inventory.movement.application.enums.StockMovementErrorCode;
import com.flowzati.archone.inventory.movement.application.result.OpenRecount;
import com.flowzati.archone.inventory.movement.application.store.CommittableStockStore;
import com.flowzati.archone.inventory.movement.application.store.StockRecountStore;
import com.flowzati.archone.inventory.movement.domain.enums.StockCountStatus;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockCount;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** 複查的共同步驟：先鎖住這個商品的庫存再讀複查，確認後更正庫存並解開那一格。 */
@Component
public class StockRecountService {

    private final StockRecountStore stockRecountStore;
    private final CommittableStockStore committableStockStore;
    private final StockCorrectionService stockCorrectionService;
    private final StockAvailabilityIncreasedPublisher availabilityPublisher;
    private final BusinessClock clock;

    public StockRecountService(
            StockRecountStore stockRecountStore,
            CommittableStockStore committableStockStore,
            StockCorrectionService stockCorrectionService,
            StockAvailabilityIncreasedPublisher availabilityPublisher,
            BusinessClock clock) {
        this.stockRecountStore = stockRecountStore;
        this.committableStockStore = committableStockStore;
        this.stockCorrectionService = stockCorrectionService;
        this.availabilityPublisher = availabilityPublisher;
        this.clock = clock;
    }

    /** 鎖住庫存之後再讀一次：等鎖的期間可能已經被別人複查完。 */
    public OpenRecount lock(UUID recountId, AccessibleOwners owners) {
        OpenRecount recount = find(recountId, owners);
        lockStock(recount);
        return find(recountId, owners);
    }

    private OpenRecount find(UUID recountId, AccessibleOwners owners) {
        return stockRecountStore
                .findOpen(recountId)
                .filter(recount -> owners.includes(recount.ownerId()))
                .orElseThrow(() -> new NotFoundException(
                        StockMovementErrorCode.STOCK_RECOUNT_NOT_FOUND,
                        "No open stock recount was found: " + recountId));
    }

    /** 等別人確認的那一次結果。 */
    public StockCount awaiting(OpenRecount recount, UUID countId) {
        return stockRecountStore
                .findCount(countId)
                .filter(count -> count.recountId().equals(recount.recountId())
                        && count.status() == StockCountStatus.AWAITING_CONFIRMATION)
                .orElseThrow(() -> new ApplicationConflictException(
                        StockMovementErrorCode.STOCK_COUNT_NOT_AWAITING,
                        "The stock count is not waiting for confirmation: " + countId));
    }

    /** 照數到的差額更正，再解開那一格；解開後才有的貨通知等貨的訂單。 */
    public void apply(OpenRecount recount, StockCount count, UUID userId, Instant at) {
        int allocatable = stockCorrectionService.adjustToCount(recount, count, userId, at);
        stockRecountStore.close(recount.recountId(), at);
        if (allocatable > 0) {
            availabilityPublisher.publish(new StockAvailabilityIncreased(
                    recount.ownerId(), recount.facilityId(), recount.locationId(), recount.skuCode(), allocatable, at));
        }
    }

    private void lockStock(OpenRecount recount) {
        committableStockStore.lockAndFind(
                recount.ownerId(), recount.facilityId(), List.of(recount.skuCode()), clock.today());
    }
}
