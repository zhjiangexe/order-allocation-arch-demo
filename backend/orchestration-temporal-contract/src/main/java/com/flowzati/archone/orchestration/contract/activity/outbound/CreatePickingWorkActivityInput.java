package com.flowzati.archone.orchestration.contract.activity.outbound;

import com.flowzati.archone.orchestration.contract.activity.inventory.AssignedStockMove;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** 儲位已決定，請 Outbound 建立揀貨工作。 */
public record CreatePickingWorkActivityInput(String processId, UUID stockOperationId, List<AssignedStockMove> moves) {

    public CreatePickingWorkActivityInput {
        if (processId == null || processId.isBlank()) {
            throw new IllegalArgumentException("Process ID is required");
        }
        Objects.requireNonNull(stockOperationId, "Stock operation ID is required");
        moves = List.copyOf(moves);
        if (moves.isEmpty()) {
            throw new IllegalArgumentException("Picking work requires assigned moves");
        }
    }
}
