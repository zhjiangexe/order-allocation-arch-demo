package com.flowzati.archone.inventory.movement.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.time.Instant;
import java.util.UUID;

/** @param requestId 由畫面產生；重送時相同，只記一次 */
public record RequestStockRecountCommand(
        UUID requestId, UUID stockQuantId, AccessibleOwners owners, UUID userId, String reason, Instant requestedAt) {}
