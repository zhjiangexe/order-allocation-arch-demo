package com.flowzati.archone.logisticsdata.entrypoint.rest.response;

import com.flowzati.archone.logisticsdata.domain.aggregate.Carrier;
import com.flowzati.archone.logisticsdata.domain.valueobject.CarrierDetails;
import java.util.UUID;

public record CarrierResponse(
        UUID carrierId,
        String code,
        String name,
        boolean weightRequired,
        boolean sharedTrackingNoAllowed,
        boolean disabled) {

    public static CarrierResponse from(Carrier carrier) {
        CarrierDetails details = carrier.getDetails();
        return new CarrierResponse(
                carrier.getId(),
                details.code(),
                details.name(),
                details.weightRequired(),
                details.sharedTrackingNoAllowed(),
                details.disabled());
    }
}
