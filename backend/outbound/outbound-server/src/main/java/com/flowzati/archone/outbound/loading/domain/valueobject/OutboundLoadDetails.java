package com.flowzati.archone.outbound.loading.domain.valueobject;

import java.time.Instant;
import java.util.UUID;

/**
 * 班車開了以後還可以修改的內容。
 *
 * @param dockDoorId 停在哪個門口；箱子要放到這裡
 * @param plannedDepartureAt 預計離開的時間
 */
public record OutboundLoadDetails(UUID dockDoorId, Instant plannedDepartureAt) {

    public OutboundLoadDetails {
        if (dockDoorId == null || plannedDepartureAt == null) {
            throw new IllegalArgumentException("Outbound load requires a dock door and a planned departure time");
        }
    }
}
