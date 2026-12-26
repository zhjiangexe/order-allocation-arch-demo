package com.flowzati.archone.inbound.application.service;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.NotFoundException;
import com.flowzati.archone.inbound.application.enums.InboundApplicationErrorCode;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 鎖住入庫單、執行一個動作並存檔；不屬於呼叫者可存取貨主的入庫單視為不存在。 */
@Service
public class InboundOrderUpdateService {

    private final InboundOrderStore inboundOrderStore;

    public InboundOrderUpdateService(InboundOrderStore inboundOrderStore) {
        this.inboundOrderStore = inboundOrderStore;
    }

    @Transactional
    public InboundOrder update(UUID inboundOrderId, AccessibleOwners owners, Consumer<InboundOrder> action) {
        InboundOrder order = inboundOrderStore
                .findByIdForUpdate(inboundOrderId)
                .filter(found -> owners.includes(found.ownerId()))
                .orElseThrow(() -> new NotFoundException(
                        InboundApplicationErrorCode.ORDER_NOT_FOUND, "Inbound order not found: " + inboundOrderId));
        action.accept(order);
        inboundOrderStore.save(order);
        return order;
    }

    /** 由系統更新含有這筆上架紀錄的入庫單；沒有任何入庫單使用這個編號時不做事。 */
    @Transactional
    public void updateOrderOfPutaway(UUID putawayId, Consumer<InboundOrder> action) {
        inboundOrderStore
                .findIdByPutawayId(putawayId)
                .ifPresent(inboundOrderId -> update(inboundOrderId, AccessibleOwners.all(), action));
    }

    @Transactional
    public InboundOrder updateArrival(
            UUID inboundOrderId, UUID arrivalId, AccessibleOwners owners, Consumer<InboundOrder> action) {
        return update(inboundOrderId, owners, order -> {
            if (order.arrival(arrivalId).isEmpty()) {
                throw new NotFoundException(
                        InboundApplicationErrorCode.ARRIVAL_NOT_FOUND, "Arrival not found: " + arrivalId);
            }
            action.accept(order);
        });
    }
}
