package com.flowzati.archone.inventory.location.infrastructure.persistence.jpa.store;

import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.inventory.location.application.enums.StockLocationErrorCode;
import com.flowzati.archone.inventory.location.application.store.StockLocationStore;
import com.flowzati.archone.inventory.location.domain.entity.StockLocation;
import com.flowzati.archone.inventory.location.domain.enums.LocationUsageType;
import com.flowzati.archone.inventory.location.infrastructure.persistence.jpa.mapper.StockLocationMapper;
import com.flowzati.archone.inventory.location.infrastructure.persistence.jpa.repository.JpaStockLocationRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class StockLocationStoreAdapter implements StockLocationStore {

    /** 倉庫是否存在由外鍵檢查，因為倉庫主檔不屬於這個模組。 */
    private static final String FACILITY_CONSTRAINT = "fk_stock_locations_facility";

    private final JpaStockLocationRepository jpaStockLocationRepository;

    public StockLocationStoreAdapter(JpaStockLocationRepository jpaStockLocationRepository) {
        this.jpaStockLocationRepository = jpaStockLocationRepository;
    }

    @Override
    public void save(StockLocation location) {
        // 紀錄以 JDBC 寫入並參照這一列，必須先寫進資料庫。
        try {
            jpaStockLocationRepository.saveAndFlush(StockLocationMapper.toEntity(location));
        } catch (DataIntegrityViolationException exception) {
            if (String.valueOf(exception.getMostSpecificCause().getMessage()).contains(FACILITY_CONSTRAINT)) {
                throw new NotFoundException(
                        StockLocationErrorCode.FACILITY_NOT_FOUND, "Facility not found: " + location.getFacilityId());
            }
            throw exception;
        }
    }

    @Override
    public Optional<StockLocation> findById(UUID locationId) {
        if (locationId == null) {
            return Optional.empty();
        }
        return jpaStockLocationRepository.findById(locationId).map(StockLocationMapper::toDomain);
    }

    @Override
    @Transactional
    public Optional<StockLocation> findByIdForUpdate(UUID locationId) {
        return jpaStockLocationRepository.findLockedById(locationId).map(StockLocationMapper::toDomain);
    }

    @Override
    public Optional<StockLocation> findByCode(UUID facilityId, String code) {
        return jpaStockLocationRepository
                .findByFacilityIdAndCode(facilityId, code)
                .map(StockLocationMapper::toDomain);
    }

    @Override
    public Optional<StockLocation> findVirtual(LocationUsageType usage) {
        return jpaStockLocationRepository.findFirstByUsageOrderByCode(usage).map(StockLocationMapper::toDomain);
    }
}
