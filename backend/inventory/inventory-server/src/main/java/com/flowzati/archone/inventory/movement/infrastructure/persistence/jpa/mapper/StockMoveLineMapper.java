package com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.mapper;

import com.flowzati.archone.inventory.movement.domain.entity.StockMoveLine;
import com.flowzati.archone.inventory.movement.infrastructure.persistence.jpa.model.StockMoveLineEntity;

public final class StockMoveLineMapper {

    private StockMoveLineMapper() {}

    public static StockMoveLineEntity toEntity(StockMoveLine stockMoveLine) {
        return new StockMoveLineEntity(
                stockMoveLine.id(), stockMoveLine.moveId(), stockMoveLine.stockQuantId(), stockMoveLine.quantity());
    }

    public static StockMoveLine toDomain(StockMoveLineEntity entity) {
        return new StockMoveLine(entity.getId(), entity.getMoveId(), entity.getStockQuantId(), entity.getQuantity());
    }
}
