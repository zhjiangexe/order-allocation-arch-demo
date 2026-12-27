package com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.repository;

import com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.model.ProductEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface JpaProductRepository extends JpaRepository<ProductEntity, UUID> {

    Optional<ProductEntity> findByOwnerIdAndProductCode(UUID ownerId, String productCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ProductEntity> findLockedByOwnerIdAndProductCode(UUID ownerId, String productCode);

    List<ProductEntity> findByOwnerIdOrderByProductCodeAsc(UUID ownerId);
}
