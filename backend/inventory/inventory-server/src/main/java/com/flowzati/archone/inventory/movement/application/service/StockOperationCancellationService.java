package com.flowzati.archone.inventory.movement.application.service;

import com.flowzati.archone.inventory.movement.application.enums.StockOperationCancellationStatus;
import com.flowzati.archone.inventory.movement.application.event.StockOperationLifecycleChanged;
import com.flowzati.archone.inventory.movement.application.event.StockOperationLifecycleSnapshot;
import com.flowzati.archone.inventory.movement.application.port.StockOperationLifecycleChangedPublisher;
import com.flowzati.archone.inventory.movement.application.result.StockOperationCancellationCheckpoint;
import com.flowzati.archone.inventory.movement.application.result.StockOperationCancellationPreparation;
import com.flowzati.archone.inventory.movement.application.state.StockOperationComposite;
import com.flowzati.archone.inventory.movement.application.store.StockMoveLineStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationCancellationStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationRecordStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationStore;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockMove;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockOperation;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockOperationCancellation;
import com.flowzati.archone.inventory.movement.domain.enums.MoveState;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationCancellationState;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationRecordType;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationState;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationRecord;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Durable local transactions for an externally confirmed stock-operation cancellation. */
@Component
public class StockOperationCancellationService {

    private final StockOperationStore stockOperationStore;
    private final StockMoveStore stockMoveStore;
    private final StockMoveLineStore stockMoveLineStore;
    private final StockOperationCancellationStore stockOperationCancellationStore;
    private final StockOperationUnreserveService stockOperationUnreserveService;
    private final StockOperationRecordStore stockOperationRecordStore;
    private final StockOperationLifecycleChangedPublisher lifecyclePublisher;

    public StockOperationCancellationService(
            StockOperationStore stockOperationStore,
            StockMoveStore stockMoveStore,
            StockMoveLineStore stockMoveLineStore,
            StockOperationCancellationStore stockOperationCancellationStore,
            StockOperationUnreserveService stockOperationUnreserveService,
            StockOperationRecordStore stockOperationRecordStore,
            StockOperationLifecycleChangedPublisher lifecyclePublisher) {
        this.stockOperationStore = stockOperationStore;
        this.stockMoveStore = stockMoveStore;
        this.stockMoveLineStore = stockMoveLineStore;
        this.stockOperationCancellationStore = stockOperationCancellationStore;
        this.stockOperationUnreserveService = stockOperationUnreserveService;
        this.stockOperationRecordStore = stockOperationRecordStore;
        this.lifecyclePublisher = lifecyclePublisher;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public StockOperationCancellationPreparation prepare(
            UUID stockOperationId, UUID cancellationOperationId, Instant now) {
        StockOperationComposite operationComposite = loadOperationCompositeForUpdate(stockOperationId);
        StockOperation stockOperation = operationComposite.operation();

        if (stockOperation.state() == StockOperationState.CANCELLED) {
            operationComposite.requireHomogeneous(
                    StockOperationState.CANCELLED,
                    MoveState.CANCELLED,
                    "Cancelled stock operation requires every stock move to be cancelled");
            operationComposite.requireNoMoveLines("Cancelled stock operation must not retain move lines");
            return new StockOperationCancellationPreparation.Terminal(StockOperationCancellationStatus.COMPLETED);
        }
        if (stockOperation.state() == StockOperationState.DONE) {
            operationComposite.requireHomogeneous(
                    StockOperationState.DONE,
                    MoveState.DONE,
                    "Completed stock operation requires every stock move to be done");
            return new StockOperationCancellationPreparation.Terminal(StockOperationCancellationStatus.NOT_CANCELLABLE);
        }
        // 還沒指定儲位的單沒有現場作業要收回，取消後保留的數量立刻空出來。
        if (stockOperation.state() == StockOperationState.CONFIRMED
                || stockOperation.state() == StockOperationState.RESERVED) {
            operationComposite.requireHomogeneous(
                    stockOperation.state(),
                    MoveState.valueOf(stockOperation.state().name()),
                    "Stock operation and stock moves must share one state");
            operationComposite.requireNoMoveLines("Stock operation without locations must not retain move lines");
            StockOperationLifecycleSnapshot snapshot = operationComposite.lifecycleSnapshot(now);
            boolean heldStock = stockOperation.state() == StockOperationState.RESERVED;
            operationComposite.moves().forEach(StockMove::cancel);
            stockMoveStore.saveAll(operationComposite.moves());
            stockOperation.cancel();
            stockOperationStore.save(stockOperation);
            if (heldStock) {
                stockOperationRecordStore.save(
                        StockOperationRecord.of(stockOperation.id(), StockOperationRecordType.UNRESERVED));
            }
            publishCancellation(snapshot);
            return new StockOperationCancellationPreparation.Terminal(StockOperationCancellationStatus.COMPLETED);
        }

        operationComposite.requireHomogeneous(
                StockOperationState.ASSIGNED,
                MoveState.ASSIGNED,
                "Assigned stock operation requires every stock move to be assigned");
        operationComposite.requireExactCoverage("Assigned operation requires exact move-line coverage");
        StockOperationCancellation cancellation = stockOperationCancellationStore
                .find(stockOperationId, cancellationOperationId)
                .orElseGet(() -> stockOperationCancellationStore.save(
                        StockOperationCancellation.start(stockOperationId, cancellationOperationId, now)));
        return new StockOperationCancellationPreparation.Continue(
                new StockOperationCancellationCheckpoint(cancellation.state()));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public StockOperationCancellationCheckpoint confirmWarehouseCancellation(
            UUID stockOperationId, UUID cancellationOperationId, Instant now) {
        StockOperationCancellation cancellation = stockOperationCancellationStore
                .find(stockOperationId, cancellationOperationId)
                .orElseThrow(() -> new IllegalStateException("Stock operation cancellation was not started"));
        if (cancellation.state() == StockOperationCancellationState.STARTED) {
            cancellation.confirmExternally(now);
            cancellation = stockOperationCancellationStore.save(cancellation);
        }
        return new StockOperationCancellationCheckpoint(cancellation.state());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public StockOperationCancellationStatus complete(UUID stockOperationId, UUID cancellationOperationId, Instant now) {
        StockOperationCancellation cancellation = stockOperationCancellationStore
                .find(stockOperationId, cancellationOperationId)
                .orElseThrow(() -> new IllegalStateException("Stock operation cancellation was not started"));
        if (cancellation.state() == StockOperationCancellationState.COMPLETED) {
            return StockOperationCancellationStatus.COMPLETED;
        }
        if (cancellation.state() == StockOperationCancellationState.EXTERNAL_REJECTED) {
            return StockOperationCancellationStatus.NOT_CANCELLABLE;
        }
        if (cancellation.state() != StockOperationCancellationState.EXTERNAL_CONFIRMED) {
            throw new IllegalStateException("Local cancellation requires durable warehouse confirmation");
        }

        StockOperationComposite operationComposite = loadOperationCompositeForUpdate(stockOperationId);
        StockOperation stockOperation = operationComposite.operation();
        StockOperationLifecycleSnapshot snapshot = null;
        if (stockOperation.state() == StockOperationState.DONE) {
            throw new IllegalStateException("A completed operation cannot be cancelled");
        }
        if (stockOperation.state() == StockOperationState.RESERVED
                || stockOperation.state() == StockOperationState.ASSIGNED) {
            snapshot = stockOperationUnreserveService
                    .unreserve(stockOperationId, now)
                    .orElseThrow(
                            () -> new IllegalStateException("Assigned operation unreserve produced no before-image"));
            operationComposite = loadOperationCompositeForUpdate(stockOperationId);
            stockOperation = operationComposite.operation();
        }
        operationComposite.requireHomogeneous(
                StockOperationState.CONFIRMED,
                MoveState.CONFIRMED,
                "Unreserved stock operation requires every stock move to be confirmed");
        operationComposite.requireNoMoveLines("Unreserved stock operation must not retain move lines");
        if (snapshot == null) {
            snapshot = operationComposite.lifecycleSnapshot(now);
        }
        operationComposite.moves().forEach(StockMove::cancel);
        stockMoveStore.saveAll(operationComposite.moves());
        stockOperation.cancel();
        stockOperationStore.save(stockOperation);

        cancellation.completeLocally(now);
        stockOperationCancellationStore.save(cancellation);
        publishCancellation(snapshot);
        return StockOperationCancellationStatus.COMPLETED;
    }

    private StockOperationComposite loadOperationCompositeForUpdate(UUID stockOperationId) {
        StockOperation operation = stockOperationStore
                .lockById(stockOperationId)
                .orElseThrow(() -> new IllegalStateException("Stock operation no longer exists: " + stockOperationId));
        List<StockMove> moves = stockMoveStore.lockByStockOperationIdInIdOrder(operation.id());
        return StockOperationComposite.of(
                operation,
                moves,
                stockMoveLineStore.findByMoveIds(
                        moves.stream().map(StockMove::getId).toList()));
    }

    private void publishCancellation(StockOperationLifecycleSnapshot snapshot) {
        lifecyclePublisher.publish(StockOperationLifecycleChanged.cancelled(snapshot));
    }
}
