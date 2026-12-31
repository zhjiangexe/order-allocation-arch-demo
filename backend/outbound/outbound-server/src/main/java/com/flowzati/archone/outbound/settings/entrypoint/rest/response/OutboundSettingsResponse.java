package com.flowzati.archone.outbound.settings.entrypoint.rest.response;

import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettings;
import java.util.UUID;

public record OutboundSettingsResponse(UUID facilityId, boolean stagingRequired) {

    public static OutboundSettingsResponse from(UUID facilityId, OutboundSettings settings) {
        return new OutboundSettingsResponse(facilityId, settings.stagingRequired());
    }
}
