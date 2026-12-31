package com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.mapper;

import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.packing.domain.valueobject.CartonLine;
import com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.model.CartonEntity;
import com.flowzati.archone.outbound.packing.infrastructure.persistence.jpa.model.CartonLineEntity;

public final class CartonMapper {

    private CartonMapper() {}

    public static Carton toDomain(CartonEntity entity) {
        return Carton.rehydrate(
                entity.getId(),
                entity.getShipmentId(),
                entity.getCartonNo(),
                entity.getCarrierId(),
                entity.getLines().stream()
                        .map(line -> new CartonLine(line.getSkuCode(), line.getQuantity()))
                        .toList(),
                entity.getTrackingNo(),
                entity.getWeightGrams(),
                entity.getDockDoorId(),
                entity.getLoadId(),
                entity.getStatus(),
                entity.getPackRequestId(),
                entity.getPackedBy(),
                entity.getPackedAt());
    }

    public static CartonEntity toEntity(Carton carton) {
        CartonEntity entity = new CartonEntity(
                carton.id(),
                carton.shipmentId(),
                carton.cartonNo(),
                carton.carrierId(),
                carton.lines().stream()
                        .map(line -> new CartonLineEntity(carton.id(), line.skuCode(), line.quantity()))
                        .toList(),
                carton.packRequestId(),
                carton.packedAt(),
                carton.packedBy());
        updateEntity(entity, carton);
        return entity;
    }

    /** 內容與箱號建立後不變，只有狀態、物流單號、重量、所在的門口與班車會改。 */
    public static void updateEntity(CartonEntity entity, Carton carton) {
        if (!entity.getId().equals(carton.id())) {
            throw new IllegalArgumentException("Cannot map a different Carton to an existing entity");
        }
        entity.setStatus(carton.status());
        entity.setTrackingNo(carton.trackingNo());
        entity.setWeightGrams(carton.weightGrams());
        entity.setDockDoorId(carton.dockDoorId());
        entity.setLoadId(carton.loadId());
    }
}
