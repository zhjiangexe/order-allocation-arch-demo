package com.flowzati.archone.outbound.settings.application.usecase;

import com.flowzati.archone.outbound.settings.application.store.OutboundSettingsStore;
import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettings;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class GetOutboundSettingsUsecase {

    private final OutboundSettingsStore outboundSettingsStore;

    public GetOutboundSettingsUsecase(OutboundSettingsStore outboundSettingsStore) {
        this.outboundSettingsStore = outboundSettingsStore;
    }

    public OutboundSettings get(UUID facilityId) {
        return outboundSettingsStore.findByFacility(facilityId);
    }
}
