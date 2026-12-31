package com.flowzati.archone.outbound.loading.infrastructure.persistence.jpa.repository;

import com.flowzati.archone.outbound.loading.infrastructure.persistence.jpa.model.DockDoorEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface JpaDockDoorRepository extends JpaRepository<DockDoorEntity, UUID> {

    Optional<DockDoorEntity> findByIdAndFacilityId(UUID id, UUID facilityId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<DockDoorEntity> findLockedByIdAndFacilityId(UUID id, UUID facilityId);

    Optional<DockDoorEntity> findByFacilityIdAndCode(UUID facilityId, String code);

    List<DockDoorEntity> findByFacilityIdOrderByCodeAsc(UUID facilityId);
}
