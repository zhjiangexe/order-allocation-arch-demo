package com.flowzati.archone.inventory.movement.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.time.Instant;
import java.util.UUID;

/** @param reason 為什麼要重數 */
public record RejectStockCountCommand(
        UUID recountId, UUID countId, AccessibleOwners owners, UUID userId, String reason, Instant rejectedAt) {}
