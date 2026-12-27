package com.flowzati.archone.inventory.allocation.application.result;

import java.util.UUID;

/** One committed move-to-quant quantity and the location it has to be picked from. */
public record AssignedMoveLine(UUID stockQuantId, UUID locationId, int quantity) {

    public AssignedMoveLine {
        if (stockQuantId == null || locationId == null || quantity <= 0) {
            throw new IllegalArgumentException(
                    "Assigned move line requires stock quant, location and positive quantity");
        }
    }
}
