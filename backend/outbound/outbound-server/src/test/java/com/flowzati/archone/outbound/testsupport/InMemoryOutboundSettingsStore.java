package com.flowzati.archone.outbound.testsupport;

import com.flowzati.archone.outbound.settings.application.store.OutboundSettingsStore;
import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettings;
import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettingsRecord;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class InMemoryOutboundSettingsStore implements OutboundSettingsStore {

    private final List<OutboundSettingsRecord> records = new ArrayList<>();

    @Override
    public OutboundSettings findByFacility(UUID facilityId) {
        return findRecords(facilityId).stream()
                .findFirst()
                .map(OutboundSettingsRecord::after)
                .orElseGet(OutboundSettings::defaults);
    }

    @Override
    public OutboundSettings findByFacilityForUpdate(UUID facilityId) {
        return findByFacility(facilityId);
    }

    @Override
    public void save(OutboundSettingsRecord change) {
        records.add(change);
    }

    @Override
    public List<OutboundSettingsRecord> findRecords(UUID facilityId) {
        return records.reversed().stream()
                .filter(change -> change.facilityId().equals(facilityId))
                .toList();
    }
}
