package com.flowzati.archone.inventory.movement.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.time.Instant;
import java.util.UUID;

public record ConfirmStockCountCommand(
        UUID recountId, UUID countId, AccessibleOwners owners, UUID userId, Instant confirmedAt) {}
