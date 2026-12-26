package com.flowzati.archone.inbound.application.invocation;

import com.flowzati.archone.inbound.domain.valueobject.InboundOrderLine;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * @param inboundOrderId 由呼叫端產生；相同內容重送不會重複建立
 * @param duplicateOrderNoConfirmed 已知道同一貨主有相同單號的入庫單，仍要建立
 */
public record CreateInboundOrderCommand(
        UUID inboundOrderId,
        UUID ownerId,
        UUID facilityId,
        String externalOrderNo,
        LocalDate expectedArrivalDate,
        List<InboundOrderLine> lines,
        String note,
        boolean duplicateOrderNoConfirmed,
        UUID userId) {}
