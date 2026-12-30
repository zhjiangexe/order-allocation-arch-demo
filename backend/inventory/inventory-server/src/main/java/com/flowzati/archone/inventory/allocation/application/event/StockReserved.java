package com.flowzati.archone.inventory.allocation.application.event;

import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationSource;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** 整張單要的數量都已保留；還沒決定從哪個儲位拿。退回等待後重新保留，會再發生一次。 */
public record StockReserved(
        UUID stockOperationId,
        UUID facilityId,
        StockOperationSource source,
        UUID ownerId,
        Instant dispatchBy,
        int releasePriority,
        Instant reservedAt,
        List<Move> moves) {

    public StockReserved {
        Objects.requireNonNull(stockOperationId, "Reserved stock operation ID is required");
        Objects.requireNonNull(facilityId, "Reserved stock operation facility is required");
        Objects.requireNonNull(source, "Reserved stock operation source is required");
        Objects.requireNonNull(ownerId, "Reserved stock operation owner is required");
        Objects.requireNonNull(dispatchBy, "Reserved stock operation dispatch time is required");
        Objects.requireNonNull(reservedAt, "Reservation time is required");
        if (moves == null || moves.isEmpty()) {
            throw new IllegalArgumentException("Reserved stock operation requires moves");
        }
        moves = List.copyOf(moves);
    }

    public record Move(UUID moveId, String sourceLineId, String skuCode, int quantity) {}
}
