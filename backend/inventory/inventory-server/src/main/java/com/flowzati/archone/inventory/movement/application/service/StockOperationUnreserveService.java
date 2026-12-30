package com.flowzati.archone.inventory.movement.application.service;

import com.flowzati.archone.inventory.balance.application.store.StockQuantStore;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.movement.application.event.StockOperationLifecycleSnapshot;
import com.flowzati.archone.inventory.movement.application.state.MoveQuantAllocationSet;
import com.flowzati.archone.inventory.movement.application.state.StockOperationComposite;
import com.flowzati.archone.inventory.movement.application.store.StockMoveLineStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationRecordStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationStore;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockMove;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockOperation;
import com.flowzati.archone.inventory.movement.domain.enums.MoveState;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationRecordType;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationState;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationRecord;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Unreserves current reservation detail while preserving the canonical operation and move identities. */
@Component
public class StockOperationUnreserveService {

    private final StockOperationStore stockOperationStore;
    private final StockMoveStore stockMoveStore;
    private final StockMoveLineStore stockMoveLineStore;
    private final StockQuantStore stockQuantStore;
    private final StockOperationRecordStore stockOperationRecordStore;

    public StockOperationUnreserveService(
            StockOperationStore stockOperationStore,
            StockMoveStore stockMoveStore,
            StockMoveLineStore stockMoveLineStore,
            StockQuantStore stockQuantStore,
            StockOperationRecordStore stockOperationRecordStore) {
        this.stockOperationStore = stockOperationStore;
        this.stockMoveStore = stockMoveStore;
        this.stockMoveLineStore = stockMoveLineStore;
        this.stockQuantStore = stockQuantStore;
        this.stockOperationRecordStore = stockOperationRecordStore;
    }

    /**
     * 釋放一張作業已保留或已指定的全部庫存，但不發布事件；由呼叫端決定要發布「釋放」或「取消」。
     *
     * @return 釋放前的作業快照；作業已是 CONFIRMED（沒有預留可釋放）時為 empty
     */
    @Transactional
    public Optional<StockOperationLifecycleSnapshot> unreserve(UUID stockOperationId, Instant occurredAt) {
        if (stockOperationId == null || occurredAt == null) {
            throw new IllegalArgumentException("Stock operation identity and unreserve time are required");
        }
        StockOperation operation = stockOperationStore
                .lockById(stockOperationId)
                .orElseThrow(() -> new IllegalStateException("Stock operation no longer exists: " + stockOperationId));
        List<StockMove> moves = stockMoveStore.lockByStockOperationIdInIdOrder(stockOperationId);
        List<UUID> moveIds = moves.stream().map(StockMove::getId).toList();
        StockOperationComposite operationComposite =
                StockOperationComposite.of(operation, moves, stockMoveLineStore.findByMoveIds(moveIds));

        if (operation.state() == StockOperationState.CONFIRMED) {
            operationComposite.requireHomogeneous(
                    StockOperationState.CONFIRMED,
                    MoveState.CONFIRMED,
                    "Confirmed stock operation requires every stock move to be confirmed");
            operationComposite.requireNoMoveLines("Confirmed stock operation must not retain move lines");
            return Optional.empty();
        }
        if (operation.state() == StockOperationState.RESERVED) {
            operationComposite.requireHomogeneous(
                    StockOperationState.RESERVED,
                    MoveState.RESERVED,
                    "Reserved stock operation requires every stock move to be reserved");
            operationComposite.requireNoMoveLines("Reserved stock operation must not retain move lines");
            StockOperationLifecycleSnapshot snapshot = operationComposite.lifecycleSnapshot(occurredAt);
            returnToWaiting(operationComposite);
            return Optional.of(snapshot);
        }
        operationComposite.requireHomogeneous(
                StockOperationState.ASSIGNED,
                MoveState.ASSIGNED,
                "Only an assigned stock operation can unreserve stock; stock-move state must be homogeneous");
        operationComposite.requireExactCoverage("Assigned move lines must exactly cover every stock move");
        StockOperationLifecycleSnapshot snapshot = operationComposite.lifecycleSnapshot(occurredAt);

        MoveQuantAllocationSet allocationSet = MoveQuantAllocationSet.fromMoveLines(operationComposite.lines());
        List<StockQuant> stockQuants = allocationSet.validateAndOrder(
                stockQuantStore.lockByIds(allocationSet.stockQuantIds()), operationComposite);

        stockQuants.forEach(stockQuant -> {
            stockQuant.unreserve(allocationSet.quantityForStockQuant(stockQuant.getId()));
            stockQuantStore.save(stockQuant);
        });
        stockMoveLineStore.deleteByMoveIds(operationComposite.moveIds());
        returnToWaiting(operationComposite);
        return Optional.of(snapshot);
    }

    private void returnToWaiting(StockOperationComposite operationComposite) {
        operationComposite.moves().forEach(StockMove::unreserve);
        stockMoveStore.saveAll(operationComposite.moves());
        operationComposite.operation().unreserve();
        stockOperationStore.save(operationComposite.operation());
        stockOperationRecordStore.save(
                StockOperationRecord.of(operationComposite.operation().id(), StockOperationRecordType.UNRESERVED));
    }
}
