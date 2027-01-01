package com.flowzati.archone.inventory.movement.application.service;

import com.flowzati.archone.inventory.balance.application.store.StockQuantStore;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.movement.application.enums.StockOperationCancellationStatus;
import com.flowzati.archone.inventory.movement.application.event.StockOperationLifecycleChanged;
import com.flowzati.archone.inventory.movement.application.event.StockOperationLifecycleSnapshot;
import com.flowzati.archone.inventory.movement.application.invocation.CancelStockOperationCommand.PickedGoods;
import com.flowzati.archone.inventory.movement.application.port.StockOperationLifecycleChangedPublisher;
import com.flowzati.archone.inventory.movement.application.state.MoveQuantAllocationSet;
import com.flowzati.archone.inventory.movement.application.state.StockOperationComposite;
import com.flowzati.archone.inventory.movement.application.store.PickShortageStore;
import com.flowzati.archone.inventory.movement.application.store.PutbackHoldStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveLineStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationRecordStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationStore;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockMove;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockOperation;
import com.flowzati.archone.inventory.movement.domain.entity.StockMoveLine;
import com.flowzati.archone.inventory.movement.domain.enums.MoveState;
import com.flowzati.archone.inventory.movement.domain.enums.PickShortageStatus;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationRecordType;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationState;
import com.flowzati.archone.inventory.movement.domain.valueobject.PutbackHold;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationRecord;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * 取消一張庫存作業。在呼叫端 Usecase 的交易內執行；重送時結果相同。
 *
 * <p>還沒指定儲位的單可以直接取消。已指定儲位的單，貨可能已經被拿走，要等倉庫回報哪些揀走了：沒揀的立刻放掉，
 * 揀走的繼續占住，放回儲位後才空出來。
 */
@Component
public class StockOperationCancellationService {

    private final StockOperationStore stockOperationStore;
    private final StockMoveStore stockMoveStore;
    private final StockMoveLineStore stockMoveLineStore;
    private final StockQuantStore stockQuantStore;
    private final PutbackHoldStore putbackHoldStore;
    private final PickShortageStore pickShortageStore;
    private final StockOperationRecordStore stockOperationRecordStore;
    private final StockOperationLifecycleChangedPublisher lifecyclePublisher;

    public StockOperationCancellationService(
            StockOperationStore stockOperationStore,
            StockMoveStore stockMoveStore,
            StockMoveLineStore stockMoveLineStore,
            StockQuantStore stockQuantStore,
            PutbackHoldStore putbackHoldStore,
            PickShortageStore pickShortageStore,
            StockOperationRecordStore stockOperationRecordStore,
            StockOperationLifecycleChangedPublisher lifecyclePublisher) {
        this.stockOperationStore = stockOperationStore;
        this.stockMoveStore = stockMoveStore;
        this.stockMoveLineStore = stockMoveLineStore;
        this.stockQuantStore = stockQuantStore;
        this.putbackHoldStore = putbackHoldStore;
        this.pickShortageStore = pickShortageStore;
        this.stockOperationRecordStore = stockOperationRecordStore;
        this.lifecyclePublisher = lifecyclePublisher;
    }

    /** 訂單取消了，但倉庫還沒回報：只取消還沒指定儲位的單。 */
    public StockOperationCancellationStatus cancelIfUnassigned(UUID stockOperationId, Instant now) {
        StockOperationComposite operationComposite = loadOperationCompositeForUpdate(stockOperationId);
        return operationComposite.operation().state() == StockOperationState.ASSIGNED
                ? StockOperationCancellationStatus.AWAITING_WAREHOUSE
                : cancel(operationComposite, List.of(), now);
    }

    /** 倉庫已停下這張單，並說明哪些貨已經揀走。 */
    public StockOperationCancellationStatus cancel(UUID stockOperationId, List<PickedGoods> pickedGoods, Instant now) {
        return cancel(loadOperationCompositeForUpdate(stockOperationId), pickedGoods, now);
    }

    private StockOperationCancellationStatus cancel(
            StockOperationComposite operationComposite, List<PickedGoods> pickedGoods, Instant now) {
        StockOperation operation = operationComposite.operation();
        if (operation.state() == StockOperationState.CANCELLED) {
            return StockOperationCancellationStatus.CANCELLED;
        }
        if (operation.state() == StockOperationState.DONE) {
            return StockOperationCancellationStatus.NOT_CANCELLABLE;
        }
        operationComposite.requireHomogeneous(
                operation.state(),
                MoveState.valueOf(operation.state().name()),
                "Stock operation and stock moves must share one state");
        StockOperationLifecycleSnapshot snapshot = operationComposite.lifecycleSnapshot(now);
        if (operation.state() == StockOperationState.ASSIGNED) {
            releaseUnpickedStock(operationComposite, pickedGoods);
        } else {
            if (!pickedGoods.isEmpty()) {
                throw new IllegalStateException(
                        "Goods cannot be picked before locations are assigned: " + operation.id());
            }
            operationComposite.requireNoMoveLines("Stock operation without locations must not retain move lines");
            // 還在等貨的單沒有占用庫存，取消時沒有東西可以放掉。
            if (operation.state() == StockOperationState.RESERVED) {
                stockOperationRecordStore.save(
                        StockOperationRecord.of(operation.id(), StockOperationRecordType.UNRESERVED));
            }
        }
        operationComposite.moves().forEach(StockMove::cancel);
        stockMoveStore.saveAll(operationComposite.moves());
        operation.cancel();
        stockOperationStore.save(operation);
        lifecyclePublisher.publish(StockOperationLifecycleChanged.cancelled(snapshot));
        return StockOperationCancellationStatus.CANCELLED;
    }

    private void releaseUnpickedStock(StockOperationComposite operationComposite, List<PickedGoods> pickedGoods) {
        operationComposite.requireExactCoverage("Assigned move lines must exactly cover every stock move");
        operationComposite
                .waitingShortages()
                .forEach(shortage ->
                        pickShortageStore.updateStatus(shortage.pickTaskId(), PickShortageStatus.CANCELLED));
        if (operationComposite.lines().isEmpty()) {
            // 全部都缺，沒有占住任何庫存。
            return;
        }
        UUID stockOperationId = operationComposite.operation().id();
        MoveQuantAllocationSet allocationSet = MoveQuantAllocationSet.fromMoveLines(operationComposite.lines());
        List<StockQuant> stockQuants = allocationSet.validateAndOrder(
                stockQuantStore.lockByIds(allocationSet.stockQuantIds()), operationComposite);

        List<PutbackHold> holds = holdsOf(stockOperationId, pickedGoods, operationComposite.lines(), stockQuants);
        Map<UUID, Integer> heldByQuant = new LinkedHashMap<>();
        holds.forEach(hold -> heldByQuant.merge(hold.stockQuantId(), hold.heldQuantity(), Math::addExact));

        boolean released = false;
        for (StockQuant stockQuant : stockQuants) {
            int unpicked = allocationSet.quantityForStockQuant(stockQuant.getId())
                    - heldByQuant.getOrDefault(stockQuant.getId(), 0);
            if (unpicked > 0) {
                stockQuant.unreserve(unpicked);
                stockQuantStore.save(stockQuant);
                released = true;
            }
        }
        stockMoveLineStore.deleteByMoveIds(operationComposite.moveIds());
        if (released) {
            stockOperationRecordStore.save(
                    StockOperationRecord.of(stockOperationId, StockOperationRecordType.UNRESERVED));
        }
        if (!holds.isEmpty()) {
            putbackHoldStore.saveAll(holds);
            stockOperationRecordStore.save(StockOperationRecord.withLines(
                    stockOperationId,
                    StockOperationRecordType.HELD_FOR_PUTBACK,
                    heldByQuant.entrySet().stream()
                            .map(held -> new StockOperationRecord.Line(held.getKey(), held.getValue()))
                            .toList()));
        }
    }

    /** 倉庫只知道儲位與效期；同一格同效期有好幾個入庫日時，從早的開始算。 */
    private static List<PutbackHold> holdsOf(
            UUID stockOperationId,
            List<PickedGoods> pickedGoods,
            List<StockMoveLine> lines,
            List<StockQuant> orderedStockQuants) {
        Map<UUID, Integer> remainingByLine = new HashMap<>();
        lines.forEach(line -> remainingByLine.put(line.id(), line.quantity()));
        List<PutbackHold> holds = new ArrayList<>();
        for (PickedGoods picked : pickedGoods) {
            int uncovered = picked.quantity();
            for (StockQuant stockQuant : orderedStockQuants) {
                if (!stockQuant.getLocationId().equals(picked.sourceLocationId())
                        || !Objects.equals(stockQuant.getExpiryDate(), picked.expiryDate())) {
                    continue;
                }
                for (StockMoveLine line : lines) {
                    if (!line.moveId().equals(picked.stockMoveId())
                            || !line.stockQuantId().equals(stockQuant.getId())) {
                        continue;
                    }
                    int quantity = Math.min(uncovered, remainingByLine.get(line.id()));
                    if (quantity > 0) {
                        holds.add(PutbackHold.of(picked.pickTaskId(), stockQuant.getId(), stockOperationId, quantity));
                        remainingByLine.merge(line.id(), -quantity, Integer::sum);
                        uncovered -= quantity;
                    }
                }
            }
            if (uncovered > 0) {
                throw new IllegalStateException(
                        "Picked goods exceed what was assigned to the pick task: " + picked.pickTaskId());
            }
        }
        return holds;
    }

    private StockOperationComposite loadOperationCompositeForUpdate(UUID stockOperationId) {
        StockOperation operation = stockOperationStore
                .lockById(stockOperationId)
                .orElseThrow(() -> new IllegalStateException("Stock operation no longer exists: " + stockOperationId));
        List<StockMove> moves = stockMoveStore.lockByStockOperationIdInIdOrder(operation.id());
        return StockOperationComposite.withShortages(
                operation,
                moves,
                stockMoveLineStore.findByMoveIds(
                        moves.stream().map(StockMove::getId).toList()),
                pickShortageStore.findWaitingByStockOperationId(operation.id()));
    }
}
