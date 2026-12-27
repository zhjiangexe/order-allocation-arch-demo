package com.flowzati.archone.inventory.balance.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.UUID;

public record ListStockRecordsQuery(AccessibleOwners owners, UUID facilityId, int limit) {}
