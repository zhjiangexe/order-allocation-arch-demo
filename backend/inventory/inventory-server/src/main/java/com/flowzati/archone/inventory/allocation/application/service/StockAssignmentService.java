package com.flowzati.archone.inventory.allocation.application.service;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inventory.allocation.application.enums.StockAssignmentOutcome;
import com.flowzati.archone.inventory.allocation.application.event.StockOperationAssigned;
import com.flowzati.archone.inventory.allocation.application.event.StockReservationLost;
import com.flowzati.archone.inventory.allocation.application.port.StockOperationAssignedPublisher;
import com.flowzati.archone.inventory.allocation.application.port.StockReservationLostPublisher;
import com.flowzati.archone.inventory.allocation.application.result.AssignedMove;
import com.flowzati.archone.inventory.allocation.application.result.AssignedMoveLine;
import com.flowzati.archone.inventory.allocation.application.result.StockLocationAssignment;
import com.flowzati.archone.inventory.allocation.application.result.StockOperationAssignmentResult;
import com.flowzati.archone.inventory.allocation.application.store.MixedExpiryLocationStore;
import com.flowzati.archone.inventory.allocation.application.store.StockAllocationSupplyStore;
import com.flowzati.archone.inventory.allocation.domain.service.StockAllocationPlanner;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockAllocationProposal;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockMoveDemand;
import com.flowzati.archone.inventory.allocation.domain.valueobject.StockOperationDemand;
import com.flowzati.archone.inventory.balance.application.store.StockQuantStore;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.movement.application.state.MoveQuantAllocationSet;
import com.flowzati.archone.inventory.movement.application.state.StockOperationComposite;
import com.flowzati.archone.inventory.movement.application.store.CommittableStockStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveLineStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationRecordStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationTypeStore;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockMove;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockOperation;
import com.flowzati.archone.inventory.movement.domain.entity.StockMoveLine;
import com.flowzati.archone.inventory.movement.domain.entity.StockOperationType;
import com.flowzati.archone.inventory.movement.domain.enums.MoveState;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationRecordType;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationState;
import com.flowzati.archone.inventory.movement.domain.valueobject.CommittableStock;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationRecord;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** 派工時為一張已保留的單決定從哪些儲位拿。在呼叫端 Usecase 的交易內執行。 */
@Component
public class StockAssignmentService {

    private final StockOperationStore stockOperationStore;
    private final StockMoveStore stockMoveStore;
    private final StockMoveLineStore stockMoveLineStore;
    private final StockQuantStore stockQuantStore;
    private final StockOperationTypeStore stockOperationTypeStore;
    private final CommittableStockStore committableStockStore;
    private final StockAllocationSupplyStore stockAllocationSupplyStore;
    private final MixedExpiryLocationStore mixedExpiryLocationStore;
    private final StockOperationRecordStore stockOperationRecordStore;
    private final StockAllocationPlanner planner;
    private final StockOperationAssignedPublisher assignmentPublisher;
    private final StockReservationLostPublisher reservationLostPublisher;

    public StockAssignmentService(
            StockOperationStore stockOperationStore,
            StockMoveStore stockMoveStore,
            StockMoveLineStore stockMoveLineStore,
            StockQuantStore stockQuantStore,
            StockOperationTypeStore stockOperationTypeStore,
            CommittableStockStore committableStockStore,
            StockAllocationSupplyStore stockAllocationSupplyStore,
            MixedExpiryLocationStore mixedExpiryLocationStore,
            StockOperationRecordStore stockOperationRecordStore,
            StockAllocationPlanner planner,
            StockOperationAssignedPublisher assignmentPublisher,
            StockReservationLostPublisher reservationLostPublisher) {
        this.stockOperationStore = stockOperationStore;
        this.stockMoveStore = stockMoveStore;
        this.stockMoveLineStore = stockMoveLineStore;
        this.stockQuantStore = stockQuantStore;
        this.stockOperationTypeStore = stockOperationTypeStore;
        this.committableStockStore = committableStockStore;
        this.stockAllocationSupplyStore = stockAllocationSupplyStore;
        this.mixedExpiryLocationStore = mixedExpiryLocationStore;
        this.stockOperationRecordStore = stockOperationRecordStore;
        this.planner = planner;
        this.assignmentPublisher = assignmentPublisher;
        this.reservationLostPublisher = reservationLostPublisher;
    }

    /**
     * 依效期決定整張單從哪些儲位拿。保留的數量不夠時整張退回等待，不會只指定一部分。
     *
     * <p>可能被重送：已指定過就重新發布同一份結果，已退回等待就再通知一次，讓下游能補齊。
     *
     * @param releaseId 這一次放行的識別碼，原樣放進結果；沒有提供時為 {@code null}
     */
    public StockLocationAssignment assign(UUID stockOperationId, UUID releaseId, LocalDate today, Instant occurredAt) {
        StockOperationComposite operationComposite = loadOperationCompositeForUpdate(stockOperationId);
        return switch (operationComposite.operation().state()) {
            case RESERVED -> assignReserved(operationComposite, releaseId, today, occurredAt);
            case ASSIGNED -> published(reconstructCommittedResult(operationComposite), releaseId);
            case CONFIRMED -> waiting(operationComposite, occurredAt);
            case DONE, CANCELLED -> StockLocationAssignment.without(StockAssignmentOutcome.CLOSED);
        };
    }

    private StockLocationAssignment assignReserved(
            StockOperationComposite operationComposite, UUID releaseId, LocalDate today, Instant occurredAt) {
        operationComposite.requireHomogeneous(
                StockOperationState.RESERVED,
                MoveState.RESERVED,
                "Reserved stock operation requires every stock move to be reserved");
        operationComposite.requireNoMoveLines("Reserved stock operation must not retain move lines");
        StockOperationDemand demand = demandOf(operationComposite, today);
        committableStockStore.lockAndFind(demand.ownerId(), demand.facilityId(), demand.skuCodes(), today);
        // 已鎖住這些商品的全部庫存列，計算完到寫入之間不會被別人改掉。
        StockAllocationProposal proposal = planner.plan(
                demand,
                stockAllocationSupplyStore.findBySku(demand.ownerId(), demand.facilityId(), demand.skuCodes(), today));
        if (!proposal.isReady()) {
            return loseReservation(operationComposite, occurredAt);
        }
        MoveQuantAllocationSet allocationSet = allocationSetOf(proposal);
        List<StockQuant> stockQuants = allocationSet.validateAndOrder(
                stockQuantStore.lockByIds(allocationSet.stockQuantIds()), operationComposite);
        List<StockMoveLine> moveLines = applyAllocation(operationComposite, allocationSet, stockQuants, occurredAt);
        return published(
                createAssignmentResult(
                        operationComposite.operation(), operationComposite.moves(), moveLines, stockQuants, occurredAt),
                releaseId);
    }

    /**
     * 放著等放行的期間，貨過期或變得不夠新鮮，已經不夠給全部的單時，把這張單退回等待；還夠就不動。
     *
     * @return 是否由這次呼叫退回等待
     */
    public boolean loseReservationIfShort(UUID stockOperationId, LocalDate today, Instant occurredAt) {
        StockOperationComposite operationComposite = loadOperationCompositeForUpdate(stockOperationId);
        if (operationComposite.operation().state() != StockOperationState.RESERVED) {
            return false;
        }
        StockOperationDemand demand = demandOf(operationComposite, today);
        Map<String, CommittableStock> stocks =
                committableStockStore.lockAndFind(demand.ownerId(), demand.facilityId(), demand.skuCodes(), today);
        boolean shortOfStock = demand.moves().stream()
                .anyMatch(move -> stocks.get(move.skuCode())
                        .shortFrom()
                        .filter(threshold -> !move.earliestExpiry().isBefore(threshold))
                        .isPresent());
        if (!shortOfStock) {
            return false;
        }
        loseReservation(operationComposite, occurredAt);
        return true;
    }

    private StockLocationAssignment loseReservation(StockOperationComposite operationComposite, Instant occurredAt) {
        operationComposite.moves().forEach(StockMove::unreserve);
        stockMoveStore.saveAll(operationComposite.moves());
        operationComposite.operation().unreserve();
        stockOperationStore.save(operationComposite.operation());
        stockOperationRecordStore.save(StockOperationRecord.of(
                stockOperationId(operationComposite), StockOperationRecordType.RESERVATION_LOST));
        return waiting(operationComposite, occurredAt);
    }

    private StockLocationAssignment published(StockOperationAssignmentResult result, UUID releaseId) {
        assignmentPublisher.publish(StockOperationAssigned.from(result, releaseId));
        return StockLocationAssignment.assigned(result);
    }

    /**
     * 出貨單收回後拿掉已指定的儲位，數量仍然保留。可能被重送，也可能在儲位決定之前就到：沒有指定儲位時不做任何事。
     *
     * @return 是否由這次呼叫拿掉儲位
     */
    public boolean unassign(UUID stockOperationId) {
        StockOperationComposite operationComposite = loadOperationCompositeForUpdate(stockOperationId);
        if (operationComposite.operation().state() != StockOperationState.ASSIGNED) {
            return false;
        }
        operationComposite.requireHomogeneous(
                StockOperationState.ASSIGNED,
                MoveState.ASSIGNED,
                "Assigned stock operation has inconsistent stock-move state");
        operationComposite.requireExactCoverage("Assigned move lines must exactly cover every stock move");
        MoveQuantAllocationSet allocationSet = MoveQuantAllocationSet.fromMoveLines(operationComposite.lines());
        List<StockQuant> stockQuants = allocationSet.validateAndOrder(
                stockQuantStore.lockByIds(allocationSet.stockQuantIds()), operationComposite);
        for (StockQuant stockQuant : stockQuants) {
            stockQuant.unreserve(allocationSet.quantityForStockQuant(stockQuant.getId()));
            stockQuantStore.save(stockQuant);
        }
        stockMoveLineStore.deleteByMoveIds(operationComposite.moveIds());
        operationComposite.moves().forEach(StockMove::unassign);
        stockMoveStore.saveAll(operationComposite.moves());
        operationComposite.operation().unassign();
        stockOperationStore.save(operationComposite.operation());
        stockOperationRecordStore.save(StockOperationRecord.of(
                stockOperationId(operationComposite), StockOperationRecordType.LOCATIONS_UNASSIGNED));
        return true;
    }

    private StockLocationAssignment waiting(StockOperationComposite operationComposite, Instant occurredAt) {
        StockOperation operation = operationComposite.operation();
        reservationLostPublisher.publish(new StockReservationLost(operation.id(), operation.source(), occurredAt));
        return StockLocationAssignment.without(StockAssignmentOutcome.WAITING_FOR_STOCK);
    }

    private StockOperationDemand demandOf(StockOperationComposite operationComposite, LocalDate today) {
        StockOperation operation = operationComposite.operation();
        return new StockOperationDemand(
                operation.id(),
                operation.ownerId(),
                stockOperationType(operation).facilityId(),
                operation.assignmentPolicy(),
                operationComposite.moves().stream()
                        .map(move -> new StockMoveDemand(
                                move.getId(),
                                move.getSourceLineId(),
                                move.getLineSequence(),
                                move.getSkuCode(),
                                move.getDemandQuantity(),
                                move.earliestAcceptableExpiry(today)))
                        .toList());
    }

    private StockOperationType stockOperationType(StockOperation operation) {
        return stockOperationTypeStore
                .findById(operation.stockOperationTypeId())
                .orElseThrow(() -> new IllegalStateException(
                        "Stock operation type no longer exists: " + operation.stockOperationTypeId()));
    }

    private StockOperationComposite loadOperationCompositeForUpdate(UUID stockOperationId) {
        StockOperation operation = stockOperationStore
                .lockById(stockOperationId)
                .orElseThrow(() -> new IllegalStateException("Stock operation no longer exists: " + stockOperationId));
        List<StockMove> moves = stockMoveStore.lockByStockOperationIdInIdOrder(operation.id());
        List<StockMoveLine> moveLines = stockMoveLineStore.findByMoveIds(
                moves.stream().map(StockMove::getId).toList());
        return StockOperationComposite.of(operation, moves, moveLines);
    }

    private static MoveQuantAllocationSet allocationSetOf(StockAllocationProposal proposal) {
        return MoveQuantAllocationSet.of(proposal.proposedMoveLines().stream()
                .map(line -> new MoveQuantAllocationSet.MoveQuantAllocation(
                        line.moveId(), line.stockQuantId(), line.quantity()))
                .toList());
    }

    private List<StockMoveLine> applyAllocation(
            StockOperationComposite operationComposite,
            MoveQuantAllocationSet allocationSet,
            List<StockQuant> lockedStockQuants,
            Instant occurredAt) {
        reserveStock(allocationSet, lockedStockQuants);
        List<StockMoveLine> moveLines = allocationSet.allocations().stream()
                .map(allocation -> new StockMoveLine(
                        IdGenerator.nextId(), allocation.moveId(), allocation.stockQuantId(), allocation.quantity()))
                .toList();
        stockMoveLineStore.saveAll(moveLines);
        operationComposite.moves().forEach(move -> move.assign(occurredAt));
        stockMoveStore.saveAll(operationComposite.moves());
        operationComposite.operation().assign();
        stockOperationStore.save(operationComposite.operation());
        stockOperationRecordStore.save(StockOperationRecord.withLines(
                stockOperationId(operationComposite),
                StockOperationRecordType.LOCATIONS_ASSIGNED,
                moveLines.stream()
                        .map(line -> new StockOperationRecord.Line(line.stockQuantId(), line.quantity()))
                        .toList()));
        return moveLines;
    }

    private static UUID stockOperationId(StockOperationComposite operationComposite) {
        return operationComposite.operation().id();
    }

    private void reserveStock(MoveQuantAllocationSet allocationSet, List<StockQuant> lockedStockQuants) {
        for (StockQuant stockQuant : lockedStockQuants) {
            stockQuant.reserve(allocationSet.quantityForStockQuant(stockQuant.getId()));
            stockQuantStore.save(stockQuant);
        }
    }

    private StockOperationAssignmentResult reconstructCommittedResult(StockOperationComposite operationComposite) {
        operationComposite.requireHomogeneous(
                StockOperationState.ASSIGNED,
                MoveState.ASSIGNED,
                "Assigned stock operation has inconsistent stock-move state");
        operationComposite.requireExactCoverage("Assigned move lines must exactly cover every stock move");
        Set<Instant> assignedTimes = operationComposite.moves().stream()
                .map(StockMove::getAssignedAt)
                .collect(Collectors.toSet());
        if (assignedTimes.size() != 1 || assignedTimes.contains(null)) {
            throw new IllegalStateException("Assigned stock moves have inconsistent assignment times");
        }
        return createAssignmentResult(
                operationComposite.operation(),
                operationComposite.moves(),
                operationComposite.lines(),
                stockQuantStore.findByIds(operationComposite.lines().stream()
                        .map(StockMoveLine::stockQuantId)
                        .toList()),
                assignedTimes.iterator().next());
    }

    private StockOperationAssignmentResult createAssignmentResult(
            StockOperation operation,
            List<StockMove> moves,
            List<StockMoveLine> moveLines,
            List<StockQuant> stockQuants,
            Instant assignedAt) {
        Map<UUID, StockQuant> stockQuantsById =
                stockQuants.stream().collect(Collectors.toMap(StockQuant::getId, Function.identity()));
        // 重新發布時依當下的庫存重算：之後才放進同一格的別種效期，也要提醒拿的人分辨。
        Set<UUID> mixedExpiryStockQuants = mixedExpiryLocationStore.findStockQuantsStoredWithAnotherExpiry(
                moveLines.stream().map(StockMoveLine::stockQuantId).toList());
        Map<UUID, List<StockMoveLine>> moveLinesByMove = moveLines.stream()
                .collect(Collectors.groupingBy(StockMoveLine::moveId, LinkedHashMap::new, Collectors.toList()));
        List<AssignedMove> assignedMoves = moves.stream()
                .sorted(Comparator.comparingInt(StockMove::getLineSequence).thenComparing(StockMove::getId))
                .map(move -> new AssignedMove(
                        move.getId(),
                        move.getSourceLineId(),
                        move.getLineSequence(),
                        move.getSkuCode(),
                        move.getDemandQuantity(),
                        moveLinesByMove.getOrDefault(move.getId(), List.of()).stream()
                                .sorted(Comparator.comparing(StockMoveLine::stockQuantId))
                                .map(moveLine -> {
                                    StockQuant stockQuant = stockQuantsById.get(moveLine.stockQuantId());
                                    return new AssignedMoveLine(
                                            moveLine.stockQuantId(),
                                            stockQuant.getLocationId(),
                                            moveLine.quantity(),
                                            stockQuant.getExpiryDate(),
                                            mixedExpiryStockQuants.contains(moveLine.stockQuantId()));
                                })
                                .toList()))
                .toList();
        if (moveLinesByMove.keySet().stream()
                .anyMatch(moveId ->
                        assignedMoves.stream().noneMatch(move -> move.moveId().equals(moveId)))) {
            throw new IllegalStateException("Assigned stock operation contains a move line for a foreign stock move");
        }

        return new StockOperationAssignmentResult(
                operation.id(),
                operation.stockOperationTypeId(),
                stockOperationType(operation).facilityId(),
                operation.source(),
                operation.ownerId(),
                operation.fromLocationId(),
                operation.toLocationId(),
                operation.assignmentPolicy(),
                operation.dispatchBy(),
                operation.releasePriority(),
                assignedAt,
                assignedMoves);
    }
}
