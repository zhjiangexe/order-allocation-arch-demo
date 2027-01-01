package com.flowzati.archone.inventory.allocation.application.event;

import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationSource;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** 揀貨時缺的數量已經改從別的儲位拿。 */
public record PickShortageReassigned(
        UUID pickTaskId, UUID stockOperationId, StockOperationSource source, List<Pick> picks, Instant reassignedAt) {

    public PickShortageReassigned {
        Objects.requireNonNull(pickTaskId, "Pick task ID is required");
        Objects.requireNonNull(stockOperationId, "Stock operation ID is required");
        Objects.requireNonNull(source, "Stock operation source is required");
        Objects.requireNonNull(reassignedAt, "Reassignment time is required");
        picks = List.copyOf(picks);
        if (picks.isEmpty()) {
            throw new IllegalArgumentException("Reassignment requires at least one location");
        }
    }

    /** @param mixedExpiry 這個儲位同一個商品還有別的效期，拿的時候要確認效期 */
    public record Pick(UUID locationId, int quantity, LocalDate expiryDate, boolean mixedExpiry) {}
}
