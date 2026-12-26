package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inbound.application.enums.InboundOrderFilter;
import com.flowzati.archone.inbound.application.invocation.GetInboundOrderCountsQuery;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 每一種篩選各有幾張入庫單。 */
@Service
public class GetInboundOrderCountsUsecase {

    private final InboundOrderStore inboundOrderStore;
    private final BusinessClock clock;

    public GetInboundOrderCountsUsecase(InboundOrderStore inboundOrderStore, BusinessClock clock) {
        this.inboundOrderStore = inboundOrderStore;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Map<InboundOrderFilter, Long> get(GetInboundOrderCountsQuery query) {
        LocalDate today = clock.today();
        Map<InboundOrderFilter, Long> counts = new EnumMap<>(InboundOrderFilter.class);
        for (InboundOrderFilter filter : InboundOrderFilter.values()) {
            counts.put(filter, inboundOrderStore.findCount(query.owners(), filter, today));
        }
        return counts;
    }
}
