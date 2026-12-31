package com.flowzati.archone.outbound.loading.application.usecase;

import com.flowzati.archone.foundation.error.AlreadyExistsException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.loading.application.enums.DockDoorErrorCode;
import com.flowzati.archone.outbound.loading.application.invocation.CreateDockDoorCommand;
import com.flowzati.archone.outbound.loading.application.store.DockDoorRecordStore;
import com.flowzati.archone.outbound.loading.application.store.DockDoorStore;
import com.flowzati.archone.outbound.loading.domain.aggregate.DockDoor;
import com.flowzati.archone.outbound.loading.domain.valueobject.DockDoorDetails;
import com.flowzati.archone.outbound.loading.domain.valueobject.DockDoorRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 新增門口；新的門口一律是啟用的。 */
@Service
public class CreateDockDoorUsecase {

    private final DockDoorStore dockDoorStore;
    private final DockDoorRecordStore dockDoorRecordStore;
    private final BusinessClock clock;

    public CreateDockDoorUsecase(
            DockDoorStore dockDoorStore, DockDoorRecordStore dockDoorRecordStore, BusinessClock clock) {
        this.dockDoorStore = dockDoorStore;
        this.dockDoorRecordStore = dockDoorRecordStore;
        this.clock = clock;
    }

    @Transactional
    public DockDoor create(CreateDockDoorCommand command) {
        if (dockDoorStore.findByCode(command.facilityId(), command.code()).isPresent()) {
            throw new AlreadyExistsException(
                    DockDoorErrorCode.CODE_EXISTS, "Dock door code already exists: " + command.code());
        }
        DockDoor dockDoor = new DockDoor(
                IdGenerator.nextId(), command.facilityId(), new DockDoorDetails(command.code(), command.name(), false));
        dockDoorStore.save(dockDoor);
        dockDoorRecordStore.save(
                new DockDoorRecord(dockDoor.id(), null, dockDoor.details(), null, clock.instant(), command.userId()));
        return dockDoor;
    }
}
