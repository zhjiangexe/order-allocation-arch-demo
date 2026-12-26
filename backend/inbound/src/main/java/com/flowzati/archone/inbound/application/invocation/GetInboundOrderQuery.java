package com.flowzati.archone.inbound.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.UUID;

/** @param owners 不屬於這些貨主的入庫單視為不存在 */
public record GetInboundOrderQuery(UUID inboundOrderId, AccessibleOwners owners) {}
