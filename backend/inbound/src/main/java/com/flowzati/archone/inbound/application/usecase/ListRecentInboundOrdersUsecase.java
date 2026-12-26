package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.inbound.application.invocation.ListRecentInboundOrdersQuery;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ListRecentInboundOrdersUsecase {

    private final InboundOrderStore inboundOrderStore;

    public ListRecentInboundOrdersUsecase(InboundOrderStore inboundOrderStore) {
        this.inboundOrderStore = inboundOrderStore;
    }

    public List<InboundOrder> list(ListRecentInboundOrdersQuery query) {
        return inboundOrderStore.findRecent(query.owners(), query.externalOrderNo(), query.limit());
    }
}
