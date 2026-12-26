package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inbound.application.invocation.ListInboundOrdersQuery;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ListInboundOrdersUsecase {

    private final InboundOrderStore inboundOrderStore;
    private final BusinessClock clock;

    public ListInboundOrdersUsecase(InboundOrderStore inboundOrderStore, BusinessClock clock) {
        this.inboundOrderStore = inboundOrderStore;
        this.clock = clock;
    }

    public List<InboundOrder> list(ListInboundOrdersQuery query) {
        return inboundOrderStore.findMatching(
                query.owners(), query.externalOrderNo(), query.filter(), clock.today(), query.limit());
    }
}
