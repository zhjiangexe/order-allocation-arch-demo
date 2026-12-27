package com.flowzati.archone.inventory.allocation.application.state;

import java.util.UUID;

/** One stock-consumption FIFO queue, scoped only by the facts that establish contention. */
public record AssignmentQueueKey(UUID ownerId, UUID facilityId, String skuCode) {

    public AssignmentQueueKey {
        if (ownerId == null || facilityId == null || skuCode == null || skuCode.isBlank()) {
            throw new IllegalArgumentException("Pending operation queue requires owner, facility and SKU");
        }
    }
}
