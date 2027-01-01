package com.flowzati.archone.inventory.allocation.application.event;

import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationSource;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** 揀貨時缺的數量別格也沒有，要等補貨；補到後會再發布 {@link PickShortageReassigned}。 */
public record PickShortageWaiting(
        UUID pickTaskId, UUID stockOperationId, StockOperationSource source, Instant reportedAt) {

    public PickShortageWaiting {
        Objects.requireNonNull(pickTaskId, "Pick task ID is required");
        Objects.requireNonNull(stockOperationId, "Stock operation ID is required");
        Objects.requireNonNull(source, "Stock operation source is required");
        Objects.requireNonNull(reportedAt, "Shortage time is required");
    }
}
