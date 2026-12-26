package com.flowzati.archone.orchestration.contract.activity.inbound;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** 無法增加庫存的上架紀錄；{@code startedAt} 之後已有人重試時不標示。 */
public record MarkPutawayNeedsAttentionActivityInput(UUID putawayId, Instant startedAt) {

    public MarkPutawayNeedsAttentionActivityInput {
        Objects.requireNonNull(putawayId, "Putaway ID is required");
        Objects.requireNonNull(startedAt, "Stock update start time is required");
    }
}
