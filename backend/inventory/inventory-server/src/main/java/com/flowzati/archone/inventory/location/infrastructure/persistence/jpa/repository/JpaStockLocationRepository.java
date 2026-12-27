package com.flowzati.archone.inventory.location.infrastructure.persistence.jpa.repository;

import com.flowzati.archone.inventory.location.domain.enums.LocationUsageType;
import com.flowzati.archone.inventory.location.infrastructure.persistence.jpa.model.StockLocationEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface JpaStockLocationRepository extends JpaRepository<StockLocationEntity, UUID> {

    List<StockLocationEntity> findAllByFacilityIdAndUsageOrderByCode(UUID facilityId, LocationUsageType usage);

    Optional<StockLocationEntity> findFirstByUsageOrderByCode(LocationUsageType usage);

    Optional<StockLocationEntity> findByFacilityIdAndCode(UUID facilityId, String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<StockLocationEntity> findLockedById(UUID id);
}
