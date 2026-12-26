package com.flowzati.archone.inbound.entrypoint.rest.response;

import com.flowzati.archone.inbound.application.enums.InboundOrderFilter;
import java.util.Map;

/** 每一種篩選各有幾張入庫單；同一張可能算在好幾種裡。 */
public record InboundOrderCountsResponse(
        long unfinished, long due, long awaitingInspection, long awaitingPutaway, long needsAttention, long finished) {

    public static InboundOrderCountsResponse from(Map<InboundOrderFilter, Long> counts) {
        return new InboundOrderCountsResponse(
                counts.get(InboundOrderFilter.UNFINISHED),
                counts.get(InboundOrderFilter.DUE),
                counts.get(InboundOrderFilter.AWAITING_INSPECTION),
                counts.get(InboundOrderFilter.AWAITING_PUTAWAY),
                counts.get(InboundOrderFilter.NEEDS_ATTENTION),
                counts.get(InboundOrderFilter.FINISHED));
    }
}
