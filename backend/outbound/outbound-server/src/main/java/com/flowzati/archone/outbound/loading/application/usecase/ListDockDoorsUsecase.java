package com.flowzati.archone.outbound.loading.application.usecase;

import com.flowzati.archone.outbound.loading.application.store.DockDoorStore;
import com.flowzati.archone.outbound.loading.domain.aggregate.DockDoor;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ListDockDoorsUsecase {

    private final DockDoorStore dockDoorStore;

    public ListDockDoorsUsecase(DockDoorStore dockDoorStore) {
        this.dockDoorStore = dockDoorStore;
    }

    public List<DockDoor> listByFacility(UUID facilityId) {
        return dockDoorStore.findByFacility(facilityId);
    }
}
