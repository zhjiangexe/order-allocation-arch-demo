package com.flowzati.archone.inbound.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.UUID;

/** {@code acceptedQuantity} 是調整後的數量，不是增減量。 */
public record AdjustAcceptedQuantityCommand(
        UUID inboundOrderId,
        UUID arrivalId,
        AccessibleOwners owners,
        UUID userId,
        String skuCode,
        int acceptedQuantity,
        Boolean moreExpected,
        String reason) {}
