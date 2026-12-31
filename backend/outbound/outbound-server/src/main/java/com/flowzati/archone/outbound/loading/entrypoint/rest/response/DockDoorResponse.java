package com.flowzati.archone.outbound.loading.entrypoint.rest.response;

import com.flowzati.archone.outbound.loading.domain.aggregate.DockDoor;
import java.util.UUID;

public record DockDoorResponse(UUID dockDoorId, UUID facilityId, String code, String name, boolean disabled) {

    public static DockDoorResponse from(DockDoor dockDoor) {
        return new DockDoorResponse(
                dockDoor.id(),
                dockDoor.facilityId(),
                dockDoor.details().code(),
                dockDoor.details().name(),
                dockDoor.details().disabled());
    }
}
