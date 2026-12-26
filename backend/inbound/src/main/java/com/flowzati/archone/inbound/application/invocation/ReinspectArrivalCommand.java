package com.flowzati.archone.inbound.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.inbound.domain.valueobject.ArrivalLine;
import java.util.List;
import java.util.UUID;

/** {@code lines} 是這一車有到的全部商品，不是只列有改的。 */
public record ReinspectArrivalCommand(
        UUID inboundOrderId,
        UUID arrivalId,
        AccessibleOwners owners,
        UUID userId,
        List<ArrivalLine> lines,
        Boolean moreExpected,
        String reason) {}
