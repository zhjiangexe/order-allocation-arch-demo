package com.flowzati.archone.orchestration.contract.workflow.order.invocation;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** 保留的貨不夠了，整張單退回等待；{@code lostAt} 之後重新保留的不受影響。 */
public record StockReservationLostInput(UUID stockOperationId, UUID orderId, Instant lostAt) {

    public StockReservationLostInput {
        Objects.requireNonNull(stockOperationId, "Stock operation ID is required");
        Objects.requireNonNull(orderId, "Order ID is required");
        Objects.requireNonNull(lostAt, "Reservation lost time is required");
    }
}
