package com.flowzati.archone.outbound.loading.infrastructure.persistence.jpa.store;

import com.flowzati.archone.outbound.loading.application.store.DockDoorStore;
import com.flowzati.archone.outbound.loading.domain.aggregate.DockDoor;
import com.flowzati.archone.outbound.loading.infrastructure.persistence.jpa.mapper.DockDoorMapper;
import com.flowzati.archone.outbound.loading.infrastructure.persistence.jpa.repository.JpaDockDoorRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class DockDoorStoreAdapter implements DockDoorStore {

    private final JpaDockDoorRepository repository;

    public DockDoorStoreAdapter(JpaDockDoorRepository repository) {
        this.repository = repository;
    }

    @Override
    public void save(DockDoor dockDoor) {
        // 紀錄以 JDBC 寫入並參照這一列，必須先寫進資料庫。
        repository.saveAndFlush(DockDoorMapper.toEntity(dockDoor));
    }

    @Override
    public Optional<DockDoor> findById(UUID facilityId, UUID dockDoorId) {
        return repository.findByIdAndFacilityId(dockDoorId, facilityId).map(DockDoorMapper::toDomain);
    }

    @Override
    @Transactional
    public Optional<DockDoor> findByIdForUpdate(UUID facilityId, UUID dockDoorId) {
        return repository.findLockedByIdAndFacilityId(dockDoorId, facilityId).map(DockDoorMapper::toDomain);
    }

    @Override
    public Optional<DockDoor> findByCode(UUID facilityId, String code) {
        return repository.findByFacilityIdAndCode(facilityId, code).map(DockDoorMapper::toDomain);
    }

    @Override
    public List<DockDoor> findByFacility(UUID facilityId) {
        return repository.findByFacilityIdOrderByCodeAsc(facilityId).stream()
                .map(DockDoorMapper::toDomain)
                .toList();
    }
}
