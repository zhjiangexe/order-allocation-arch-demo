package com.flowzati.archone.outbound.settings.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.settings.application.invocation.UpdateOutboundSettingsCommand;
import com.flowzati.archone.outbound.settings.application.store.OutboundSettingsStore;
import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettings;
import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettingsRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UpdateOutboundSettingsUsecase {

    private final OutboundSettingsStore outboundSettingsStore;
    private final BusinessClock clock;

    public UpdateOutboundSettingsUsecase(OutboundSettingsStore outboundSettingsStore, BusinessClock clock) {
        this.outboundSettingsStore = outboundSettingsStore;
        this.clock = clock;
    }

    /** 內容沒有改變時不新增紀錄。 */
    @Transactional
    public OutboundSettings update(UpdateOutboundSettingsCommand command) {
        OutboundSettings before = outboundSettingsStore.findByFacilityForUpdate(command.facilityId());
        if (before.equals(command.settings())) {
            return before;
        }
        outboundSettingsStore.save(new OutboundSettingsRecord(
                command.facilityId(), before, command.settings(), command.reason(), clock.instant(), command.userId()));
        return command.settings();
    }
}
