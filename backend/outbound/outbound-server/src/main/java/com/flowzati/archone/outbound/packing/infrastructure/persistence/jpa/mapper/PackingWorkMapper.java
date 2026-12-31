package com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.mapper;

import com.flowzati.archone.outbound.packing.domain.aggregate.PackingWork;
import com.flowzati.archone.outbound.packing.domain.valueobject.PackingLine;
import com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.model.PackingLineEntity;
import com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.model.PackingWorkEntity;

public final class PackingWorkMapper {

    private PackingWorkMapper() {}

    public static PackingWork toDomain(PackingWorkEntity entity) {
        return PackingWork.rehydrate(
                entity.getId(),
                entity.getShipmentId(),
                entity.getLines().stream()
                        .map(line -> new PackingLine(line.getSkuCode(), line.getQuantity()))
                        .toList(),
                entity.getStatus(),
                entity.getStartedBy(),
                entity.getStartedAt(),
                entity.getCompletedBy(),
                entity.getCompletedAt());
    }

    public static PackingWorkEntity toEntity(PackingWork work) {
        PackingWorkEntity entity = new PackingWorkEntity(
                work.id(),
                work.shipmentId(),
                work.lines().stream()
                        .map(line -> new PackingLineEntity(work.id(), line.skuCode(), line.quantity()))
                        .toList(),
                work.startedAt(),
                work.startedBy());
        updateEntity(entity, work);
        return entity;
    }

    /** 要裝的內容與開始的資料建立後不變，只有狀態與完成的資料會改。 */
    public static void updateEntity(PackingWorkEntity entity, PackingWork work) {
        if (!entity.getId().equals(work.id())) {
            throw new IllegalArgumentException("Cannot map a different PackingWork to an existing entity");
        }
        entity.setStatus(work.status());
        entity.setCompletedAt(work.completedAt());
        entity.setCompletedBy(work.completedBy());
    }
}
