package com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.mapper;

import com.flowzati.archone.inventory.movement.domain.aggregate.StockMove;
import com.flowzati.archone.inventory.movement.domain.valueobject.ExpiryRequirement;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.model.StockMoveEntity;

/** Canonical Stock Move persistence mapping. */
public final class StockMoveMapper {

    private StockMoveMapper() {}

    public static StockMoveEntity toEntity(StockMove move) {
        ExpiryRequirement expiryRequirement = move.getExpiryRequirement();
        return new StockMoveEntity(
                move.getId(),
                move.getStockOperationId(),
                move.getReferenceId(),
                move.getOwnerId(),
                move.getSkuCode(),
                move.getFromLocationId(),
                move.getToLocationId(),
                move.getSourceLineId(),
                move.getLineSequence(),
                move.getDemandQuantity(),
                expiryRequirement == null ? null : expiryRequirement.minRemainingDays(),
                expiryRequirement == null ? null : expiryRequirement.minExpiryDate(),
                move.getState(),
                move.getCreatedAt(),
                move.getAssignedAt(),
                move.getVersion());
    }

    public static StockMove toDomain(StockMoveEntity entity) {
        return new StockMove(
                entity.getId(),
                entity.getStockOperationId(),
                entity.getReferenceId(),
                entity.getOwnerId(),
                entity.getSkuCode(),
                entity.getFromLocationId(),
                entity.getToLocationId(),
                entity.getSourceLineId(),
                entity.getLineSequence(),
                entity.getDemandQuantity(),
                entity.getMinExpiryDate() == null
                        ? null
                        : new ExpiryRequirement(entity.getMinRemainingDays(), entity.getMinExpiryDate()),
                entity.getState(),
                entity.getCreatedAt(),
                entity.getAssignedAt(),
                entity.getVersion());
    }
}
