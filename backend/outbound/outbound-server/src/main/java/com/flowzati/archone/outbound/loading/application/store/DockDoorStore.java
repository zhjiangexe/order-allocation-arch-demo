package com.flowzati.archone.outbound.loading.application.store;

import com.flowzati.archone.outbound.loading.domain.aggregate.DockDoor;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DockDoorStore {

    void save(DockDoor dockDoor);

    /** 不屬於這座倉庫的門口視為不存在。 */
    Optional<DockDoor> findById(UUID facilityId, UUID dockDoorId);

    /** 鎖住這個門口，直到交易結束。 */
    Optional<DockDoor> findByIdForUpdate(UUID facilityId, UUID dockDoorId);

    Optional<DockDoor> findByCode(UUID facilityId, String code);

    /** 這座倉庫的全部門口，包含已停用的，以代碼遞增排序。 */
    List<DockDoor> findByFacility(UUID facilityId);
}
