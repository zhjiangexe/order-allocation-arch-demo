package com.flowzati.archone.orchestration.contract.activity.inbound;

import java.util.Objects;
import java.util.UUID;

/** 庫存已增加的上架紀錄。 */
public record MarkPutawayStockedActivityInput(UUID putawayId) {

    public MarkPutawayStockedActivityInput {
        Objects.requireNonNull(putawayId, "Putaway ID is required");
    }
}
