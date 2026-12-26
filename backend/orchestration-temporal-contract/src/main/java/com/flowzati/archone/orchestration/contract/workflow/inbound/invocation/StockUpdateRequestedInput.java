package com.flowzati.archone.orchestration.contract.workflow.inbound.invocation;

import java.time.Instant;
import java.util.Objects;

/** 一次增加庫存的要求；{@code startedAt} 是這次開始等待的時間，用來分辨是否為新的要求。 */
public record StockUpdateRequestedInput(Instant startedAt) {

    public StockUpdateRequestedInput {
        Objects.requireNonNull(startedAt, "Stock update start time is required");
    }
}
