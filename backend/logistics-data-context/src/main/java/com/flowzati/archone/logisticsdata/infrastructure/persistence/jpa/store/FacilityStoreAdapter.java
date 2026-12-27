package com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.store;

import com.flowzati.archone.foundation.error.ApplicationRuleViolationException;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.logisticsdata.application.enums.CatalogErrorCode;
import com.flowzati.archone.logisticsdata.application.store.FacilityStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Facility;
import com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.mapper.FacilityMapper;
import com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.model.OwnerFacilityEntity;
import com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.model.OwnerFacilityPrimaryKey;
import com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.repository.JpaFacilityRepository;
import com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.repository.JpaOwnerFacilityRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class FacilityStoreAdapter implements FacilityStore {

    /** 是否有儲位由資料庫檢查，因為儲位不屬於這個模組。 */
    private static final String LOCATION_REQUIRED_CONSTRAINT = "ck_owner_facilities_facility_has_location";

    private final JpaFacilityRepository repository;
    private final JpaOwnerFacilityRepository assignmentRepository;

    public FacilityStoreAdapter(JpaFacilityRepository repository, JpaOwnerFacilityRepository assignmentRepository) {
        this.repository = repository;
        this.assignmentRepository = assignmentRepository;
    }

    @Override
    public void save(Facility facility) {
        // 紀錄以 JDBC 寫入並參照這一列，必須先寫進資料庫。
        repository.saveAndFlush(FacilityMapper.toEntity(facility));
    }

    @Override
    public void assign(UUID ownerId, UUID facilityId) {
        if (!repository.existsById(facilityId)) {
            throw new NotFoundException(CatalogErrorCode.FACILITY_NOT_FOUND, "Facility not found: " + facilityId);
        }
        try {
            assignmentRepository.saveAndFlush(new OwnerFacilityEntity(ownerId, facilityId));
        } catch (DataIntegrityViolationException exception) {
            if (String.valueOf(exception.getMostSpecificCause().getMessage()).contains(LOCATION_REQUIRED_CONSTRAINT)) {
                throw new ApplicationRuleViolationException(
                        CatalogErrorCode.FACILITY_HAS_NO_LOCATION, "The facility has no location: " + facilityId);
            }
            throw exception;
        }
    }

    @Override
    public void unassign(UUID ownerId, UUID facilityId) {
        try {
            assignmentRepository.deleteById(new OwnerFacilityPrimaryKey(ownerId, facilityId));
            assignmentRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            throw new ApplicationRuleViolationException(
                    CatalogErrorCode.FACILITY_IN_USE,
                    "The owner already has orders or inbound orders at the facility: " + facilityId);
        }
    }

    @Override
    public Optional<Facility> findById(UUID facilityId) {
        return repository.findById(facilityId).map(FacilityMapper::toDomain);
    }

    @Override
    @Transactional
    public Optional<Facility> findByIdForUpdate(UUID facilityId) {
        return repository.findLockedById(facilityId).map(FacilityMapper::toDomain);
    }

    @Override
    public List<Facility> findAll() {
        return repository.findAllByOrderByCodeAsc().stream()
                .map(FacilityMapper::toDomain)
                .toList();
    }

    @Override
    public Optional<Facility> findByCode(String code) {
        return repository.findByCode(code).map(FacilityMapper::toDomain);
    }

    @Override
    public List<Facility> findByOwner(UUID ownerId) {
        return repository.findAssignedTo(ownerId).stream()
                .map(FacilityMapper::toDomain)
                .toList();
    }
}
