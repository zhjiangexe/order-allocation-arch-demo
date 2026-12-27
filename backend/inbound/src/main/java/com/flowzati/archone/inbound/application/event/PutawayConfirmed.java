package com.flowzati.archone.inbound.application.event;

import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.entity.Putaway;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** 一批貨已放進儲位，等待加入庫存。庫存尚未增加時會再發布一次，內容不變。 */
public record PutawayConfirmed(
        UUID putawayId,
        UUID inboundOrderId,
        UUID ownerId,
        UUID facilityId,
        UUID locationId,
        String skuCode,
        LocalDate inDate,
        LocalDate expiryDate,
        int quantity,
        Instant putAwayAt,
        UUID putAwayBy) {

    public static PutawayConfirmed of(InboundOrder order, Putaway putaway) {
        return new PutawayConfirmed(
                putaway.id(),
                order.id(),
                order.ownerId(),
                order.facilityId(),
                putaway.locationId(),
                putaway.skuCode(),
                putaway.inDate(),
                putaway.expiryDate(),
                putaway.quantity(),
                putaway.putAway().at(),
                putaway.putAway().userId());
    }
}
