package com.flowzati.archone.fulfillment.application.invocation;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** 庫存已保留整張訂單的數量。 */
public record RecordStockReservedCommand(
        UUID stockOperationId,
        UUID orderId,
        UUID ownerId,
        UUID facilityId,
        List<ReservedStockMoveLine> moves,
        Instant dispatchBy,
        int releasePriority,
        Instant reservedAt) {

    public RecordStockReservedCommand {
        moves = List.copyOf(moves);
    }
}
