package com.flowzati.archone.ordering.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.UUID;

/** @param owners 不屬於這些貨主的訂單視為不存在 */
public record GetOrderQuery(UUID orderId, AccessibleOwners owners) {}
