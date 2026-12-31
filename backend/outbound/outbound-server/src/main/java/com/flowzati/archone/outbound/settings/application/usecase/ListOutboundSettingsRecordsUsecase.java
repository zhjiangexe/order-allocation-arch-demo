package com.flowzati.archone.outbound.settings.application.usecase;

import com.flowzati.archone.outbound.settings.application.store.OutboundSettingsStore;
import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettingsRecord;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ListOutboundSettingsRecordsUsecase {

    private final OutboundSettingsStore outboundSettingsStore;

    public ListOutboundSettingsRecordsUsecase(OutboundSettingsStore outboundSettingsStore) {
        this.outboundSettingsStore = outboundSettingsStore;
    }

    public List<OutboundSettingsRecord> listByFacility(UUID facilityId) {
        return outboundSettingsStore.findRecords(facilityId);
    }
}
