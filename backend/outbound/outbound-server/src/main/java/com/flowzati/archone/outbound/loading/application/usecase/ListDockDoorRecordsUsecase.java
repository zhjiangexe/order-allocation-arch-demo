package com.flowzati.archone.outbound.loading.application.usecase;

import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.loading.application.enums.DockDoorErrorCode;
import com.flowzati.archone.outbound.loading.application.store.DockDoorRecordStore;
import com.flowzati.archone.outbound.loading.application.store.DockDoorStore;
import com.flowzati.archone.outbound.loading.domain.valueobject.DockDoorRecord;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ListDockDoorRecordsUsecase {

    private final DockDoorStore dockDoorStore;
    private final DockDoorRecordStore dockDoorRecordStore;

    public ListDockDoorRecordsUsecase(DockDoorStore dockDoorStore, DockDoorRecordStore dockDoorRecordStore) {
        this.dockDoorStore = dockDoorStore;
        this.dockDoorRecordStore = dockDoorRecordStore;
    }

    public List<DockDoorRecord> listByDockDoor(UUID facilityId, UUID dockDoorId) {
        if (dockDoorStore.findById(facilityId, dockDoorId).isEmpty()) {
            throw new NotFoundException(DockDoorErrorCode.NOT_FOUND, "Dock door not found: " + dockDoorId);
        }
        return dockDoorRecordStore.findByDockDoor(dockDoorId);
    }
}
