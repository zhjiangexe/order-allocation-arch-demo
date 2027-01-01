package com.flowzati.archone.inventory.allocation.application.service;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inventory.allocation.application.event.PickShortageReassigned;
import com.flowzati.archone.inventory.allocation.application.event.PickShortageWaiting;
import com.flowzati.archone.inventory.allocation.application.invocation.ReportPickShortageCommand;
import com.flowzati.archone.inventory.allocation.application.port.PickShortageReassignedPublisher;
import com.flowzati.archone.inventory.allocation.application.port.PickShortageWaitingPublisher;
import com.flowzati.archone.inventory.allocation.application.state.ReservationQueueKey;
import com.flowzati.archone.inventory.allocation.application.store.MixedExpiryLocationStore;
import com.flowzati.archone.inventory.allocation.application.store.StockAllocationSupplyStore;
import com.flowzati.archone.inventory.allocation.domain.service.StockAllocationPlanner;
import com.flowzati.archone.inventory.allocation.domain.valueobject.ProposedMoveLine;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockAllocationProposal;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockMoveDemand;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockOperationDemand;
import com.flowzati.archone.inventory.balance.application.store.StockQuantStore;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.movement.application.store.CommittableStockStore;
import com.flowzati.archone.inventory.movement.application.store.PickShortageStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveLineStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationRecordStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationTypeStore;
import com.flowzati.archone.inventory.movement.application.store.StockRecountStore;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockMove;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockOperation;
import com.flowzati.archone.inventory.movement.domain.entity.StockMoveLine;
import com.flowzati.archone.inventory.movement.domain.enums.PickShortageStatus;
import com.flowzati.archone.inventory.movement.domain.enums.RecountCause;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationRecordType;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationState;
import com.flowzati.archone.inventory.movement.domain.valueobject.CommittableStock;
import com.flowzati.archone.inventory.movement.domain.valueobject.PickShortage;
import com.flowzati.archone.inventory.movement.domain.valueobject.RecountReport;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationRecord;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * 揀貨時缺的數量：改從別格拿，別格也沒有就等補貨。在呼叫端 Usecase 的交易內執行。
 *
 * <p>只用沒有答應給別張單的貨。同一個商品有好幾筆在等時，先回報的先補，後面的不會因為數量少就先拿走。
 */
@Component
public class PickShortageService {

    private final StockOperationStore stockOperationStore;
    private final StockOperationTypeStore stockOperationTypeStore;
    private final StockMoveStore stockMoveStore;
    private final StockMoveLineStore stockMoveLineStore;
    private final StockQuantStore stockQuantStore;
    private final StockRecountStore stockRecountStore;
    private final PickShortageStore pickShortageStore;
    private final CommittableStockStore committableStockStore;
    private final StockAllocationSupplyStore stockAllocationSupplyStore;
    private final MixedExpiryLocationStore mixedExpiryLocationStore;
    private final StockOperationRecordStore stockOperationRecordStore;
    private final StockAllocationPlanner planner;
    private final PickShortageReassignedPublisher reassignedPublisher;
    private final PickShortageWaitingPublisher waitingPublisher;
    private final BusinessClock clock;

    public PickShortageService(
            StockOperationStore stockOperationStore,
            StockOperationTypeStore stockOperationTypeStore,
            StockMoveStore stockMoveStore,
            StockMoveLineStore stockMoveLineStore,
            StockQuantStore stockQuantStore,
            StockRecountStore stockRecountStore,
            PickShortageStore pickShortageStore,
            CommittableStockStore committableStockStore,
            StockAllocationSupplyStore stockAllocationSupplyStore,
            MixedExpiryLocationStore mixedExpiryLocationStore,
            StockOperationRecordStore stockOperationRecordStore,
            StockAllocationPlanner planner,
            PickShortageReassignedPublisher reassignedPublisher,
            PickShortageWaitingPublisher waitingPublisher,
            BusinessClock clock) {
        this.stockOperationStore = stockOperationStore;
        this.stockOperationTypeStore = stockOperationTypeStore;
        this.stockMoveStore = stockMoveStore;
        this.stockMoveLineStore = stockMoveLineStore;
        this.stockQuantStore = stockQuantStore;
        this.stockRecountStore = stockRecountStore;
        this.pickShortageStore = pickShortageStore;
        this.committableStockStore = committableStockStore;
        this.stockAllocationSupplyStore = stockAllocationSupplyStore;
        this.mixedExpiryLocationStore = mixedExpiryLocationStore;
        this.stockOperationRecordStore = stockOperationRecordStore;
        this.planner = planner;
        this.reassignedPublisher = reassignedPublisher;
        this.waitingPublisher = waitingPublisher;
        this.clock = clock;
    }

    /**
     * 記下缺的數量並停用那一格，再找別格的貨。
     *
     * <p>訂單已經取消時不用再找貨，但那一格的數量還是不對，仍然要停用等複查。
     */
    public void report(ReportPickShortageCommand command) {
        StockOperation operation = lockOperation(command.stockOperationId());
        if (pickShortageStore.exists(command.pickTaskId())) {
            return;
        }
        StockMove move = lockMove(operation, command.stockMoveId());
        UUID facilityId = facilityIdOf(operation);
        lockStock(operation, facilityId, move);
        UUID recountId = stockRecountStore.open(
                operation.ownerId(),
                command.locationId(),
                move.getSkuCode(),
                new RecountReport(
                        command.pickTaskId(),
                        RecountCause.valueOf(command.reason().name()),
                        command.quantity(),
                        null,
                        command.reportedAt(),
                        command.reportedBy()));
        PickShortage shortage = new PickShortage(
                command.pickTaskId(),
                operation.id(),
                move.getId(),
                command.locationId(),
                recountId,
                command.quantity(),
                command.reason(),
                operation.state() == StockOperationState.CANCELLED
                        ? PickShortageStatus.CANCELLED
                        : PickShortageStatus.WAITING,
                command.reportedAt(),
                command.reportedBy());
        pickShortageStore.create(shortage);
        if (shortage.status() == PickShortageStatus.CANCELLED) {
            return;
        }
        if (operation.state() != StockOperationState.ASSIGNED) {
            throw new IllegalStateException(
                    "Only an assigned stock operation can be picked short, was " + operation.state());
        }
        removeFromLocation(shortage, command);
        if (!fill(operation, facilityId, move, shortage)) {
            waitingPublisher.publish(new PickShortageWaiting(
                    shortage.pickTaskId(), operation.id(), operation.source(), shortage.reportedAt()));
        }
    }

    /**
     * 補到貨時，先補給等最久的那一筆。
     *
     * @return 是否補上了一筆；呼叫端可以再試下一筆
     */
    public boolean fillNext(ReservationQueueKey queueKey) {
        Optional<PickShortage> longestWaiting = findLongestWaiting(queueKey);
        if (longestWaiting.isEmpty()) {
            return false;
        }
        StockOperation operation = lockOperation(longestWaiting.orElseThrow().stockOperationId());
        StockMove move = lockMove(operation, longestWaiting.orElseThrow().moveId());
        // 等到鎖之後再讀一次：這一筆可能剛被取消或補上。
        return findLongestWaiting(queueKey)
                .filter(longestWaiting.orElseThrow()::isSamePick)
                .map(shortage -> fill(operation, queueKey.facilityId(), move, shortage))
                .orElse(false);
    }

    private boolean fill(StockOperation operation, UUID facilityId, StockMove move, PickShortage shortage) {
        String skuCode = move.getSkuCode();
        LocalDate earliestExpiry = move.earliestAcceptableExpiry(clock.today());
        // 在等補貨的數量都算已經答應；這一筆排第一，所以不用扣掉後面的。
        int usable = lockStock(operation, facilityId, move).quantityForFirstWaitingShortage(earliestExpiry);
        boolean firstInLine = pickShortageStore
                .findLongestWaiting(operation.ownerId(), facilityId, skuCode)
                .filter(shortage::isSamePick)
                .isPresent();
        if (!firstInLine || usable < shortage.quantity()) {
            return false;
        }
        StockAllocationProposal proposal = planner.plan(
                new StockOperationDemand(
                        operation.id(),
                        operation.ownerId(),
                        facilityId,
                        operation.assignmentPolicy(),
                        List.of(new StockMoveDemand(
                                move.getId(),
                                move.getSourceLineId(),
                                move.getLineSequence(),
                                skuCode,
                                shortage.quantity(),
                                earliestExpiry))),
                stockAllocationSupplyStore.findBySku(operation.ownerId(), facilityId, Set.of(skuCode), clock.today()));
        if (!proposal.isReady()) {
            return false;
        }
        reassign(operation, move, shortage, proposal.proposedMoveLines());
        return true;
    }

    private void reassign(
            StockOperation operation, StockMove move, PickShortage shortage, List<ProposedMoveLine> proposedMoveLines) {
        Map<UUID, StockQuant> stockQuants =
                stockQuantStore
                        .lockByIds(proposedMoveLines.stream()
                                .map(ProposedMoveLine::stockQuantId)
                                .toList())
                        .stream()
                        .collect(Collectors.toMap(StockQuant::getId, Function.identity()));
        Map<UUID, StockMoveLine> existingLines = stockMoveLineStore.findByMoveIds(List.of(move.getId())).stream()
                .collect(Collectors.toMap(StockMoveLine::stockQuantId, Function.identity()));
        List<StockMoveLine> lines = new ArrayList<>();
        for (ProposedMoveLine proposed : proposedMoveLines) {
            StockQuant stockQuant = stockQuants.get(proposed.stockQuantId());
            stockQuant.reserve(proposed.quantity());
            stockQuantStore.save(stockQuant);
            // 同一筆搬運、同一列庫存只有一筆明細：原本就有的加數量。
            StockMoveLine existing = existingLines.get(proposed.stockQuantId());
            lines.add(
                    existing == null
                            ? new StockMoveLine(
                                    IdGenerator.nextId(), move.getId(), proposed.stockQuantId(), proposed.quantity())
                            : new StockMoveLine(
                                    existing.id(),
                                    move.getId(),
                                    proposed.stockQuantId(),
                                    Math.addExact(existing.quantity(), proposed.quantity())));
        }
        stockMoveLineStore.saveAll(lines);
        pickShortageStore.updateStatus(shortage.pickTaskId(), PickShortageStatus.REASSIGNED);
        stockOperationRecordStore.save(StockOperationRecord.withLines(
                operation.id(),
                StockOperationRecordType.LOCATIONS_REASSIGNED,
                proposedMoveLines.stream()
                        .map(line -> new StockOperationRecord.Line(line.stockQuantId(), line.quantity()))
                        .toList()));
        reassignedPublisher.publish(new PickShortageReassigned(
                shortage.pickTaskId(),
                operation.id(),
                operation.source(),
                picksByLocation(proposedMoveLines, stockQuants),
                clock.instant()));
    }

    /** 同一格、同效期的好幾列庫存，揀貨的人只要拿一次。 */
    private List<PickShortageReassigned.Pick> picksByLocation(
            List<ProposedMoveLine> proposedMoveLines, Map<UUID, StockQuant> stockQuants) {
        Set<UUID> mixedExpiryStockQuants =
                mixedExpiryLocationStore.findStockQuantsStoredWithAnotherExpiry(List.copyOf(stockQuants.keySet()));
        Map<List<Object>, PickShortageReassigned.Pick> picks = new LinkedHashMap<>();
        for (ProposedMoveLine line : proposedMoveLines) {
            StockQuant stockQuant = stockQuants.get(line.stockQuantId());
            picks.merge(
                    Arrays.asList(stockQuant.getLocationId(), stockQuant.getExpiryDate()),
                    new PickShortageReassigned.Pick(
                            stockQuant.getLocationId(),
                            line.quantity(),
                            stockQuant.getExpiryDate(),
                            mixedExpiryStockQuants.contains(line.stockQuantId())),
                    (left, right) -> new PickShortageReassigned.Pick(
                            left.locationId(),
                            Math.addExact(left.quantity(), right.quantity()),
                            left.expiryDate(),
                            left.mixedExpiry() || right.mixedExpiry()));
        }
        return List.copyOf(picks.values());
    }

    /** 倉庫只知道儲位與效期；同一格同效期有好幾個入庫日時，早的算已經拿到，從晚的開始扣。 */
    private void removeFromLocation(PickShortage shortage, ReportPickShortageCommand command) {
        List<StockMoveLine> lines = stockMoveLineStore.findByMoveIds(List.of(shortage.moveId()));
        Map<UUID, StockMoveLine> linesByQuant =
                lines.stream().collect(Collectors.toMap(StockMoveLine::stockQuantId, Function.identity()));
        List<StockQuant> stockQuants = stockQuantStore.lockByIds(linesByQuant.keySet()).stream()
                .filter(stockQuant -> stockQuant.getLocationId().equals(command.locationId())
                        && Objects.equals(stockQuant.getExpiryDate(), command.expiryDate()))
                .sorted(Comparator.comparing(StockQuant::getInDate)
                        .thenComparing(StockQuant::getId)
                        .reversed())
                .toList();
        List<StockOperationRecord.Line> recordLines = new ArrayList<>();
        int remaining = shortage.quantity();
        for (StockQuant stockQuant : stockQuants) {
            StockMoveLine line = linesByQuant.get(stockQuant.getId());
            int quantity = Math.min(remaining, line.quantity());
            if (quantity == 0) {
                break;
            }
            stockQuant.unreserve(quantity);
            stockQuantStore.save(stockQuant);
            if (quantity == line.quantity()) {
                stockMoveLineStore.deleteByIds(List.of(line.id()));
            } else {
                stockMoveLineStore.saveAll(List.of(
                        new StockMoveLine(line.id(), line.moveId(), line.stockQuantId(), line.quantity() - quantity)));
            }
            recordLines.add(new StockOperationRecord.Line(stockQuant.getId(), quantity));
            remaining -= quantity;
        }
        if (remaining > 0) {
            throw new IllegalStateException(
                    "Short quantity exceeds what was assigned to the pick task: " + shortage.pickTaskId());
        }
        stockOperationRecordStore.save(
                StockOperationRecord.pickShortage(shortage.stockOperationId(), recordLines, shortage.reportedBy()));
    }

    private CommittableStock lockStock(StockOperation operation, UUID facilityId, StockMove move) {
        return committableStockStore
                .lockAndFind(operation.ownerId(), facilityId, Set.of(move.getSkuCode()), clock.today())
                .get(move.getSkuCode());
    }

    private Optional<PickShortage> findLongestWaiting(ReservationQueueKey queueKey) {
        return pickShortageStore.findLongestWaiting(queueKey.ownerId(), queueKey.facilityId(), queueKey.skuCode());
    }

    private StockOperation lockOperation(UUID stockOperationId) {
        return stockOperationStore
                .lockById(stockOperationId)
                .orElseThrow(() -> new IllegalStateException("Stock operation no longer exists: " + stockOperationId));
    }

    private StockMove lockMove(StockOperation operation, UUID stockMoveId) {
        return stockMoveStore.lockByStockOperationIdInIdOrder(operation.id()).stream()
                .filter(move -> move.getId().equals(stockMoveId))
                .findFirst()
                .orElseThrow(() ->
                        new IllegalStateException("Stock move does not belong to the stock operation: " + stockMoveId));
    }

    private UUID facilityIdOf(StockOperation operation) {
        return stockOperationTypeStore
                .findById(operation.stockOperationTypeId())
                .orElseThrow(() -> new IllegalStateException(
                        "Stock operation type no longer exists: " + operation.stockOperationTypeId()))
                .facilityId();
    }
}
