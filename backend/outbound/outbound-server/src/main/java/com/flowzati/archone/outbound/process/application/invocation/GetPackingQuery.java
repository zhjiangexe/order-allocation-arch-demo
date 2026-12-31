package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.UUID;

public record GetPackingQuery(UUID shipmentId, AccessibleOwners owners) {

    public GetPackingQuery {
        if (shipmentId == null || owners == null) {
            throw new IllegalArgumentException("Packing query requires a shipment and the caller's owners");
        }
    }
}
