package com.flowzati.archone.outbound.shipment.infrastructure.persistence.jpa.repository;

import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import com.flowzati.archone.outbound.shipment.infrastructure.persistence.jpa.model.ShipmentEntity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JpaShipmentRepository extends JpaRepository<ShipmentEntity, UUID> {

    Optional<ShipmentEntity> findByStockOperationId(UUID stockOperationId);

    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    @Query("select shipment from ShipmentEntity shipment where shipment.stockOperationId = :stockOperationId")
    Optional<ShipmentEntity> claimByStockOperationId(@Param("stockOperationId") UUID stockOperationId);

    List<ShipmentEntity> findByOrderIdOrderByCreatedAtAscIdAsc(UUID orderId);

    List<ShipmentEntity> findByFacilityIdAndStatus(UUID facilityId, ShipmentStatus status, Pageable pageable);

    @Query("select shipment.id from ShipmentEntity shipment "
            + "where shipment.status = :status and shipment.createdAt <= :cutoff "
            + "order by shipment.createdAt asc, shipment.id asc")
    List<UUID> findIdsCreatedAtOrBefore(
            @Param("status") ShipmentStatus status, @Param("cutoff") Instant cutoff, Pageable pageable);

    @Query("select shipment.id from ShipmentEntity shipment "
            + "where shipment.status = :status "
            + "order by shipment.cancellationRequestedAt asc, shipment.id asc")
    List<UUID> findIdsByStatus(@Param("status") ShipmentStatus status, Pageable pageable);
}
