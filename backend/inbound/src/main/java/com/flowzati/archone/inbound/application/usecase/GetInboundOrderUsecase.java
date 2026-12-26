package com.flowzati.archone.inbound.application.usecase;

import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.inbound.application.enums.InboundApplicationErrorCode;
import com.flowzati.archone.inbound.application.invocation.GetInboundOrderQuery;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import org.springframework.stereotype.Service;

@Service
public class GetInboundOrderUsecase {

    private final InboundOrderStore inboundOrderStore;

    public GetInboundOrderUsecase(InboundOrderStore inboundOrderStore) {
        this.inboundOrderStore = inboundOrderStore;
    }

    public InboundOrder get(GetInboundOrderQuery query) {
        return inboundOrderStore
                .findById(query.inboundOrderId())
                .filter(order -> query.owners().includes(order.ownerId()))
                .orElseThrow(() -> new NotFoundException(
                        InboundApplicationErrorCode.ORDER_NOT_FOUND,
                        "Inbound order not found: " + query.inboundOrderId()));
    }
}
