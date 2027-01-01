package com.flowzati.archone.inventory.movement.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.UUID;

public record ListStockRecountsQuery(AccessibleOwners owners, UUID facilityId) {}
