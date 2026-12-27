package com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.repository;

import com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.model.FacilityEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JpaFacilityRepository extends JpaRepository<FacilityEntity, UUID> {

    Optional<FacilityEntity> findByCode(String code);

    List<FacilityEntity> findAllByOrderByCodeAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<FacilityEntity> findLockedById(UUID id);

    /**
     * 以指派關係為起點取倉庫，順序由 {@code code} 決定。
     *
     * <p>排序不可省略：下拉選單每次載入的順序必須一致，否則畫面上的選項會無故跳動。
     */
    @Query("""
      SELECT n FROM FacilityEntity n
      WHERE EXISTS (
        SELECT 1 FROM OwnerFacilityEntity a
        WHERE a.id.facilityId = n.id AND a.id.ownerId = :ownerId
      )
      ORDER BY n.code ASC
      """)
    List<FacilityEntity> findAssignedTo(@Param("ownerId") UUID ownerId);
}
