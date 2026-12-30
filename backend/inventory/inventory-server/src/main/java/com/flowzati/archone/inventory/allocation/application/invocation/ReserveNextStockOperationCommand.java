package com.flowzati.archone.inventory.allocation.application.invocation;

import com.flowzati.archone.inventory.allocation.application.state.ReservationQueueKey;
import java.util.Objects;
import java.util.UUID;

/** Requests one assignment attempt from an already identified pending-operation queue. */
public record ReserveNextStockOperationCommand(ReservationQueueKey queueKey) {

    public ReserveNextStockOperationCommand {
        Objects.requireNonNull(queueKey, "Assignment queue key is required");
    }

    public static ReserveNextStockOperationCommand forQueue(UUID ownerId, UUID facilityId, String skuCode) {
        return new ReserveNextStockOperationCommand(new ReservationQueueKey(ownerId, facilityId, skuCode));
    }
}
