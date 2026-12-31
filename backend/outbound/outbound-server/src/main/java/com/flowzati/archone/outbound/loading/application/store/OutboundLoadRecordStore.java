package com.flowzati.archone.outbound.loading.application.store;

import com.flowzati.archone.outbound.loading.application.result.OutboundLoadRecordView;
import com.flowzati.archone.outbound.loading.domain.valueobject.OutboundLoadRecord;
import java.util.List;
import java.util.UUID;

/** 班車的操作紀錄；只能新增。 */
public interface OutboundLoadRecordStore {

    /** 必須與班車的改變在同一個交易內。 */
    void save(OutboundLoadRecord loadRecord);

    /** 由新到舊。 */
    List<OutboundLoadRecordView> findByLoad(UUID loadId);
}
