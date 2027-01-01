package com.flowzati.archone.inventory.allocation.application.event;

import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationSource;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** 要指定儲位或每天檢查時，貨已不夠（例如放到過期，或不夠新鮮），整張單退回等待；補到貨後會重新保留。 */
public record StockReservationLost(UUID stockOperationId, StockOperationSource source, Instant lostAt) {

    public StockReservationLost {
        Objects.requireNonNull(stockOperationId, "Stock operation ID is required");
        Objects.requireNonNull(source, "Stock operation source is required");
        Objects.requireNonNull(lostAt, "Reservation lost time is required");
    }
}
