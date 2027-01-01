package com.flowzati.archone.inventory.movement.application.result;

import com.flowzati.archone.inventory.movement.domain.enums.MoveState;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** One source line's requested movement and the move lines currently assigned to it. */
public record StockMoveView(
        UUID moveId,
        String sourceLineId,
        Integer lineSequence,
        String skuCode,
        int quantity,
        Integer minRemainingDays,
        MoveState state,
        Instant createdAt,
        Instant assignedAt,
        List<StockMoveLineView> moveLines) {

    public StockMoveView {
        moveLines = List.copyOf(moveLines);
    }
}
