package com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.repository;

import com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.model.SkuEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JpaSkuRepository extends JpaRepository<SkuEntity, UUID> {

    Optional<SkuEntity> findByOwnerIdAndSkuCode(UUID ownerId, String skuCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SkuEntity> findLockedByOwnerIdAndSkuCode(UUID ownerId, String skuCode);

    List<SkuEntity> findByOwnerIdAndProductCodeOrderBySkuCodeAsc(UUID ownerId, String productCode);

    /** 條碼或規格編碼等於這個值的規格。 */
    @Query(
            "SELECT sku FROM SkuEntity sku WHERE sku.ownerId = :ownerId AND (sku.barcode = :code OR sku.skuCode = :code)")
    List<SkuEntity> findByOwnerIdAndScannableCode(@Param("ownerId") UUID ownerId, @Param("code") String code);
}
