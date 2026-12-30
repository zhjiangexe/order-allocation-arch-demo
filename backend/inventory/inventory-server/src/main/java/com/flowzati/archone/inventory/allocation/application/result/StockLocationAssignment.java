package com.flowzati.archone.inventory.allocation.application.result;

import com.flowzati.archone.inventory.allocation.application.enums.StockAssignmentOutcome;
import java.util.Optional;

/** @param assignment 只有結果是 {@link StockAssignmentOutcome#ASSIGNED} 時才有 */
public record StockLocationAssignment(
        StockAssignmentOutcome outcome, Optional<StockOperationAssignmentResult> assignment) {

    public StockLocationAssignment {
        if (outcome == null || (outcome == StockAssignmentOutcome.ASSIGNED) != assignment.isPresent()) {
            throw new IllegalArgumentException("Only an assigned outcome carries an assignment");
        }
    }

    public static StockLocationAssignment assigned(StockOperationAssignmentResult assignment) {
        return new StockLocationAssignment(StockAssignmentOutcome.ASSIGNED, Optional.of(assignment));
    }

    public static StockLocationAssignment without(StockAssignmentOutcome outcome) {
        return new StockLocationAssignment(outcome, Optional.empty());
    }
}
