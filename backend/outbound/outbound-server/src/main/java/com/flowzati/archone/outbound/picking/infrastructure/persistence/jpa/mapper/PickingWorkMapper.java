package com.flowzati.archone.outbound.picking.infrastructure.persistence.jpa.mapper;

import com.flowzati.archone.outbound.picking.domain.aggregate.PickingWork;
import com.flowzati.archone.outbound.picking.domain.entity.PickTask;
import com.flowzati.archone.outbound.picking.domain.valueobject.PickShortage;
import com.flowzati.archone.outbound.picking.infrastructure.persistence.jpa.model.PickTaskEntity;
import com.flowzati.archone.outbound.picking.infrastructure.persistence.jpa.model.PickingWorkEntity;
import java.util.Objects;

public final class PickingWorkMapper {

    private PickingWorkMapper() {}

    public static PickingWork toDomain(PickingWorkEntity entity) {
        Objects.requireNonNull(entity, "PickingWork entity is required");
        return PickingWork.rehydrate(
                entity.getId(),
                entity.getShipmentId(),
                entity.getPickTasks().stream().map(PickingWorkMapper::toDomain).toList(),
                entity.getStatus(),
                entity.getPickerId(),
                entity.getStartedAt(),
                entity.getHoldingPlace());
    }

    public static PickingWorkEntity toEntity(PickingWork work) {
        PickingWorkEntity entity = new PickingWorkEntity(work.id());
        updateEntity(entity, work);
        return entity;
    }

    public static void updateEntity(PickingWorkEntity entity, PickingWork work) {
        if (!entity.getId().equals(work.id())) {
            throw new IllegalArgumentException("Cannot map a different PickingWork to an existing entity");
        }
        entity.setShipmentId(work.shipmentId());
        entity.setStatus(work.status());
        entity.setPickerId(work.pickerId());
        entity.setStartedAt(work.startedAt());
        entity.setHoldingPlace(work.holdingPlace());
        entity.replacePickTasks(
                work.pickTasks().stream().map(PickingWorkMapper::toEntity).toList());
    }

    private static PickTask toDomain(PickTaskEntity entity) {
        return PickTask.rehydrate(
                entity.getId(),
                entity.getOrderLineId(),
                entity.getMoveId(),
                entity.getSkuCode(),
                entity.getSourceLocationId(),
                entity.getRequestedQuantity(),
                entity.getExpiryDate(),
                entity.isMixedExpiry(),
                entity.getPickedQuantity(),
                entity.getStatus(),
                entity.getConfirmedAt(),
                entity.getPickedBy(),
                entity.getUnscannableReason(),
                entity.getShortageReason() == null
                        ? null
                        : new PickShortage(entity.getShortageReason(), entity.getShortageStatus()));
    }

    private static PickTaskEntity toEntity(PickTask task) {
        return new PickTaskEntity(
                task.id(),
                task.orderLineId(),
                task.moveId(),
                task.skuCode(),
                task.sourceLocationId(),
                task.requestedQuantity(),
                task.expiryDate(),
                task.mixedExpiry(),
                task.pickedQuantity(),
                task.status(),
                task.confirmedAt(),
                task.pickedBy(),
                task.unscannableReason(),
                task.shortage() == null ? null : task.shortage().reason(),
                task.shortage() == null ? null : task.shortage().status());
    }
}
