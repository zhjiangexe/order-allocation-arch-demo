package com.flowzati.archone.outbound.shipment.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.UUID;

/** 一座倉庫裡待放行、等待補貨、已放行、正在揀、等待包裝與正在包裝的出貨單。 */
public record ListReleaseQueueQuery(UUID facilityId, AccessibleOwners owners) {

    public ListReleaseQueueQuery {
        if (facilityId == null || owners == null) {
            throw new IllegalArgumentException("Release queue requires a facility and the caller's owners");
        }
    }
}
