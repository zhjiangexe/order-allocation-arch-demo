package com.flowzati.archone.inbound.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.inbound.domain.valueobject.ArrivalLine;
import java.util.List;
import java.util.UUID;

/** {@code lines} 只包含這一車有到的商品。 */
public record CompleteInspectionCommand(
        UUID inboundOrderId,
        UUID arrivalId,
        AccessibleOwners owners,
        UUID userId,
        List<ArrivalLine> lines,
        Boolean moreExpected) {}
