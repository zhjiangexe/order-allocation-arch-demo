package com.flowzati.archone.outbound.settings.entrypoint.rest.response;

import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettings;
import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettingsRecord;
import java.time.Instant;
import java.util.UUID;

public record OutboundSettingsRecordResponse(
        Instant at, UUID userId, OutboundSettings before, OutboundSettings after, String reason) {

    public static OutboundSettingsRecordResponse from(OutboundSettingsRecord change) {
        return new OutboundSettingsRecordResponse(
                change.at(), change.userId(), change.before(), change.after(), change.reason());
    }
}
