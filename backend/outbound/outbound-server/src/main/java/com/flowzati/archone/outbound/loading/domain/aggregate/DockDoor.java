package com.flowzati.archone.outbound.loading.domain.aggregate;

import com.flowzati.archone.outbound.loading.domain.valueobject.DockDoorDetails;
import java.util.UUID;

/** 倉庫的門口：班車停靠、箱子上車前集中放置的地方。 */
public class DockDoor {

    private final UUID id;
    private final UUID facilityId;
    private final DockDoorDetails details;

    public DockDoor(UUID id, UUID facilityId, DockDoorDetails details) {
        if (id == null || facilityId == null || details == null) {
            throw new IllegalArgumentException("Dock door requires its ID, facility and details");
        }
        this.id = id;
        this.facilityId = facilityId;
        this.details = details;
    }

    public UUID id() {
        return id;
    }

    public UUID facilityId() {
        return facilityId;
    }

    public DockDoorDetails details() {
        return details;
    }
}
