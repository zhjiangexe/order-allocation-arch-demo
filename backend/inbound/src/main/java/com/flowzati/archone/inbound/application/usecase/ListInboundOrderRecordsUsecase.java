package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.inbound.application.invocation.GetInboundOrderQuery;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import com.flowzati.archone.inbound.domain.valueobject.InboundOrderRecord;
import java.util.List;
import org.springframework.stereotype.Service;

/** 一張入庫單的完整操作紀錄，由舊到新。 */
@Service
public class ListInboundOrderRecordsUsecase {

    private final GetInboundOrderUsecase getInboundOrderUsecase;
    private final InboundOrderStore inboundOrderStore;

    public ListInboundOrderRecordsUsecase(
            GetInboundOrderUsecase getInboundOrderUsecase, InboundOrderStore inboundOrderStore) {
        this.getInboundOrderUsecase = getInboundOrderUsecase;
        this.inboundOrderStore = inboundOrderStore;
    }

    public List<InboundOrderRecord> list(GetInboundOrderQuery query) {
        return inboundOrderStore.findRecords(getInboundOrderUsecase.get(query).id());
    }
}
