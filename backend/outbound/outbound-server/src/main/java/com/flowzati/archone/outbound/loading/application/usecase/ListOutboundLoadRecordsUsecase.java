package com.flowzati.archone.outbound.loading.application.usecase;

import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.outbound.loading.application.enums.OutboundLoadErrorCode;
import com.flowzati.archone.outbound.loading.application.result.OutboundLoadRecordView;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadRecordStore;
import com.flowzati.archone.outbound.loading.application.store.OutboundLoadStore;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 一班車的操作紀錄，由新到舊。 */
@Service
public class ListOutboundLoadRecordsUsecase {

    private final OutboundLoadStore outboundLoadStore;
    private final OutboundLoadRecordStore outboundLoadRecordStore;

    public ListOutboundLoadRecordsUsecase(
            OutboundLoadStore outboundLoadStore, OutboundLoadRecordStore outboundLoadRecordStore) {
        this.outboundLoadStore = outboundLoadStore;
        this.outboundLoadRecordStore = outboundLoadRecordStore;
    }

    @Transactional(readOnly = true)
    public List<OutboundLoadRecordView> listByLoad(UUID facilityId, UUID loadId) {
        if (outboundLoadStore.findById(facilityId, loadId).isEmpty()) {
            throw new NotFoundException(OutboundLoadErrorCode.NOT_FOUND, "Outbound load not found: " + loadId);
        }
        return outboundLoadRecordStore.findByLoad(loadId);
    }
}
