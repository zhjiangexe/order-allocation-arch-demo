package com.flowzati.archone.outbound.picking.infrastructure.persistence.jpa.repository;

import com.flowzati.archone.outbound.picking.domain.enums.PickingWorkStatus;
import com.flowzati.archone.outbound.picking.infrastructure.persistence.jpa.model.PickingWorkEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JpaPickingWorkRepository extends JpaRepository<PickingWorkEntity, UUID> {

    Optional<PickingWorkEntity> findByShipmentId(UUID shipmentId);

    @Query("select work.shipmentId from PickingWorkEntity work where work.status = :status order by work.id asc")
    List<UUID> findShipmentIdsByStatus(@Param("status") PickingWorkStatus status, Pageable pageable);

    @Query("select distinct work from PickingWorkEntity work join work.pickTasks task where task.id = :pickTaskId")
    Optional<PickingWorkEntity> findByPickTaskId(@Param("pickTaskId") UUID pickTaskId);
}
