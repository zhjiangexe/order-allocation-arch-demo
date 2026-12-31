package com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.mapper;

import com.flowzati.archone.logisticsdata.domain.aggregate.Carrier;
import com.flowzati.archone.logisticsdata.domain.valueobject.CarrierDetails;
import com.flowzati.archone.logisticsdata.infrastructure.persistence.jpa.model.CarrierEntity;

public final class CarrierMapper {

    private CarrierMapper() {}

    public static CarrierEntity toEntity(Carrier carrier) {
        CarrierDetails details = carrier.getDetails();
        return new CarrierEntity(
                carrier.getId(),
                details.code(),
                details.name(),
                details.weightRequired(),
                details.sharedTrackingNoAllowed(),
                details.disabled());
    }

    public static Carrier toDomain(CarrierEntity entity) {
        return new Carrier(
                entity.getId(),
                new CarrierDetails(
                        entity.getCode(),
                        entity.getName(),
                        entity.isWeightRequired(),
                        entity.isSharedTrackingNoAllowed(),
                        entity.isDisabled()));
    }
}
