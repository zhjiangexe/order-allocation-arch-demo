package com.flowzati.archone.outbound.loading.infrastructure.persistence.jpa.mapper;

import com.flowzati.archone.outbound.loading.domain.aggregate.DockDoor;
import com.flowzati.archone.outbound.loading.domain.valueobject.DockDoorDetails;
import com.flowzati.archone.outbound.loading.infrastructure.persistence.jpa.model.DockDoorEntity;

public final class DockDoorMapper {

    private DockDoorMapper() {}

    public static DockDoorEntity toEntity(DockDoor dockDoor) {
        DockDoorDetails details = dockDoor.details();
        return new DockDoorEntity(
                dockDoor.id(), dockDoor.facilityId(), details.code(), details.name(), details.disabled());
    }

    public static DockDoor toDomain(DockDoorEntity entity) {
        return new DockDoor(
                entity.getId(),
                entity.getFacilityId(),
                new DockDoorDetails(entity.getCode(), entity.getName(), entity.isDisabled()));
    }
}
