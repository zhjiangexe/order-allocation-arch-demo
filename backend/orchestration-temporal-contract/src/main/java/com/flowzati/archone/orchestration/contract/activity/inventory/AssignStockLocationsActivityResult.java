package com.flowzati.archone.orchestration.contract.activity.inventory;

import java.util.List;
import java.util.Objects;

/** @param moves 每筆搬運在每個儲位要拿的數量；只有 {@code ASSIGNED} 才有內容 */
public record AssignStockLocationsActivityResult(
        AssignStockLocationsActivityStatus status, List<AssignedStockMove> moves) {

    public AssignStockLocationsActivityResult {
        Objects.requireNonNull(status, "Assignment status is required");
        moves = List.copyOf(moves);
        if ((status == AssignStockLocationsActivityStatus.ASSIGNED) == moves.isEmpty()) {
            throw new IllegalArgumentException("Only an assigned result carries moves");
        }
    }
}
