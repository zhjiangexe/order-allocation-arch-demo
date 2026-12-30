package com.flowzati.archone.orchestration.contract.workflow.order.invocation;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** 庫存已保留整張訂單的數量；退回等待後重新保留會再收到一次，{@code reservedAt} 較晚。 */
public record StockReservedInput(
        UUID stockOperationId,
        UUID orderId,
        UUID ownerId,
        UUID facilityId,
        List<ReservedStockMove> moves,
        Instant dispatchBy,
        int releasePriority,
        Instant reservedAt) {

    public StockReservedInput {
        Objects.requireNonNull(stockOperationId, "Stock operation ID is required");
        Objects.requireNonNull(orderId, "Order ID is required");
        Objects.requireNonNull(ownerId, "Owner ID is required");
        Objects.requireNonNull(facilityId, "Facility ID is required");
        Objects.requireNonNull(moves, "Reserved moves are required");
        Objects.requireNonNull(dispatchBy, "Dispatch deadline is required");
        Objects.requireNonNull(reservedAt, "Reservation time is required");
        moves = List.copyOf(moves);
        Set<UUID> moveIds = new HashSet<>();
        if (moves.isEmpty() || moves.stream().anyMatch(move -> !moveIds.add(move.moveId()))) {
            throw new IllegalArgumentException("Stock reservation requires unique moves");
        }
        if (releasePriority < 0 || releasePriority > 100) {
            throw new IllegalArgumentException("Release priority must be between 0 and 100");
        }
    }
}
