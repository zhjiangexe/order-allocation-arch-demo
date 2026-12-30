package com.flowzati.archone.inventory.movement.application.invocation;

import java.time.Instant;
import java.util.UUID;

/** 釋放一張作業目前持有的全部預留。 */
public record UnreserveStockOperationCommand(UUID stockOperationId, Instant occurredAt) {

    public UnreserveStockOperationCommand {
        if (stockOperationId == null || occurredAt == null) {
            throw new IllegalArgumentException("Stock operation identity and unreserve time are required");
        }
    }
}
