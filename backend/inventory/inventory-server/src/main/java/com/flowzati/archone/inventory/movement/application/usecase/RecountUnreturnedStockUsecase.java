package com.flowzati.archone.inventory.movement.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.balance.application.store.StockQuantStore;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.movement.application.invocation.RecountUnreturnedStockCommand;
import com.flowzati.archone.inventory.movement.application.store.CommittableStockStore;
import com.flowzati.archone.inventory.movement.application.store.PutbackHoldStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationRecordStore;
import com.flowzati.archone.inventory.movement.application.store.StockRecountStore;
import com.flowzati.archone.inventory.movement.domain.enums.RecountCause;
import com.flowzati.archone.inventory.movement.domain.valueobject.PutbackHold;
import com.flowzati.archone.inventory.movement.domain.valueobject.RecountReport;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationRecord;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 取消的訂單有已揀的貨找不到或放不回去：原來的儲位列入複查，由人數過才更正。
 *
 * <p>這幾件不再占住，帳上當作還在原來那一格；那一格同時停用，所以不會賣出去，數的時候也會算成少了這幾件。
 */
@Service
public class RecountUnreturnedStockUsecase {

    private static final String RECOUNT_REASON = "又有取消的貨沒放回這一格，要重新數";

    private final PutbackHoldStore putbackHoldStore;
    private final CommittableStockStore committableStockStore;
    private final StockQuantStore stockQuantStore;
    private final StockRecountStore stockRecountStore;
    private final StockOperationRecordStore stockOperationRecordStore;
    private final BusinessClock clock;

    public RecountUnreturnedStockUsecase(
            PutbackHoldStore putbackHoldStore,
            CommittableStockStore committableStockStore,
            StockQuantStore stockQuantStore,
            StockRecountStore stockRecountStore,
            StockOperationRecordStore stockOperationRecordStore,
            BusinessClock clock) {
        this.putbackHoldStore = putbackHoldStore;
        this.committableStockStore = committableStockStore;
        this.stockQuantStore = stockQuantStore;
        this.stockRecountStore = stockRecountStore;
        this.stockOperationRecordStore = stockOperationRecordStore;
        this.clock = clock;
    }

    @Transactional
    public void execute(RecountUnreturnedStockCommand command) {
        List<PutbackHold> holds = putbackHoldStore.lockByPickTaskId(command.pickTaskId());
        int remaining = holds.stream().mapToInt(PutbackHold::remaining).sum();
        if (command.quantity() > remaining) {
            throw new IllegalStateException("Only " + remaining + " units of pick task " + command.pickTaskId()
                    + " are waiting for putback, but " + command.quantity() + " were reported as unreturned");
        }
        // 先鎖住同商品的全部庫存列，才能開複查。
        committableStockStore.lockSameSkuInFacility(holds.getFirst().stockQuantId());
        StockQuant source = release(holds, command);
        UUID recountId = stockRecountStore.open(
                source.getOwnerId(),
                source.getLocationId(),
                source.getSkuCode(),
                new RecountReport(
                        command.reportId(),
                        RecountCause.UNRETURNED,
                        command.quantity(),
                        command.reason(),
                        command.reportedAt(),
                        command.userId()));
        // 已經數完、等別人確認的結果沒有算到這幾件；照著更正會漏掉，所以要重數。
        stockRecountStore
                .findAwaiting(recountId)
                .ifPresent(count -> stockRecountStore.saveCount(count.reject(clock.instant(), null, RECOUNT_REASON)));
    }

    /** 放回時先算早入庫的，所以這裡從晚的開始扣。 */
    private StockQuant release(List<PutbackHold> holds, RecountUnreturnedStockCommand command) {
        List<StockOperationRecord.Line> recordLines = new ArrayList<>();
        StockQuant released = null;
        int unallocated = command.quantity();
        for (PutbackHold hold : holds.reversed()) {
            int quantity = Math.min(unallocated, hold.remaining());
            if (quantity == 0) {
                continue;
            }
            putbackHoldStore.updateProgress(hold.leaveUnreturned(quantity));
            released = stockQuantStore.lockByIds(List.of(hold.stockQuantId())).stream()
                    .findFirst()
                    .orElseThrow(
                            () -> new IllegalStateException("Stock quant no longer exists: " + hold.stockQuantId()));
            released.unreserve(quantity);
            stockQuantStore.save(released);
            recordLines.add(new StockOperationRecord.Line(released.getId(), quantity));
            unallocated -= quantity;
        }
        stockOperationRecordStore.save(
                StockOperationRecord.unreturned(holds.getFirst().stockOperationId(), recordLines, command.userId()));
        return released;
    }
}
