package com.flowzati.archone.ordering.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;

public record ListRecentOrdersQuery(AccessibleOwners owners, int limit) {}
