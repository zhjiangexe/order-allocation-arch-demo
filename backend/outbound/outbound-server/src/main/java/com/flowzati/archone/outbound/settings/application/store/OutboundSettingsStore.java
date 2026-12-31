package com.flowzati.archone.outbound.settings.application.store;

import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettings;
import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettingsRecord;
import java.util.List;
import java.util.UUID;

public interface OutboundSettingsStore {

    /** 沒有改過設定的倉庫回傳預設值。 */
    OutboundSettings findByFacility(UUID facilityId);

    /** 鎖住這座倉庫的設定，直到交易結束。 */
    OutboundSettings findByFacilityForUpdate(UUID facilityId);

    /** 寫入修改後的設定並留下這筆紀錄；先以 {@link #findByFacilityForUpdate} 鎖住。 */
    void save(OutboundSettingsRecord change);

    /** 由新到舊。 */
    List<OutboundSettingsRecord> findRecords(UUID facilityId);
}
