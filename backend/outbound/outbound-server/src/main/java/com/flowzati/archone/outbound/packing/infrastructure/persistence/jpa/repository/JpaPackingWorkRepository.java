package com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.repository;

import com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.model.PackingWorkEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JpaPackingWorkRepository extends JpaRepository<PackingWorkEntity, UUID> {

    Optional<PackingWorkEntity> findByShipmentId(UUID shipmentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select work from PackingWorkEntity work where work.shipmentId = :shipmentId")
    Optional<PackingWorkEntity> lockByShipmentId(@Param("shipmentId") UUID shipmentId);
}
