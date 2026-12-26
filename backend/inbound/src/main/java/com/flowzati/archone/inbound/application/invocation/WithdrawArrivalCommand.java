package com.flowzati.archone.inbound.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.UUID;

public record WithdrawArrivalCommand(UUID inboundOrderId, UUID arrivalId, AccessibleOwners owners, UUID userId) {}
