package com.flowzati.archone.orchestration.runtime.workflow.order;

import com.flowzati.archone.orchestration.contract.workflow.order.invocation.StockReservedInput;
import com.flowzati.archone.orchestration.contract.workflow.order.result.OrderFulfillmentAllocationState;
import java.time.Instant;
import java.util.UUID;

/**
 * Workflow 觀察到的保留狀況。同一張單退回等待後會重新保留，因此保存最近一次的保留，並記住哪一次已經失效。
 *
 * <p>重新保留的 Signal 可能比「退回等待」的 Activity 回應更早到達，所以用保留時間判斷先後，不依賴到達順序。
 */
final class StockReservationState {

    private boolean requested;
    private StockReservedInput latest;
    private Instant lostAt;

    OrderFulfillmentAllocationState state() {
        if (isReserved()) {
            return OrderFulfillmentAllocationState.COMMITTED;
        }
        return requested ? OrderFulfillmentAllocationState.REQUESTED : OrderFulfillmentAllocationState.NOT_REQUESTED;
    }

    void markRequested() {
        requested = true;
    }

    boolean isRequested() {
        return requested;
    }

    void recordReserved(StockReservedInput reservation) {
        if (latest != null) {
            if (!latest.stockOperationId().equals(reservation.stockOperationId())
                    || (latest.reservedAt().equals(reservation.reservedAt()) && !latest.equals(reservation))) {
                throw WorkflowFailures.invariantViolation("Workflow received conflicting stock reservation facts");
            }
            if (!reservation.reservedAt().isAfter(latest.reservedAt())) {
                return;
            }
        }
        latest = reservation;
    }

    /** 這個時間以前（含）的保留已失效；更晚的保留不受影響。同一次失效可能由 Activity 與 Signal 各通知一次。 */
    void markLost(Instant occurredAt) {
        if (lostAt == null || occurredAt.isAfter(lostAt)) {
            lostAt = occurredAt;
        }
    }

    boolean isReserved() {
        return latest != null && (lostAt == null || latest.reservedAt().isAfter(lostAt));
    }

    StockReservedInput latest() {
        return latest;
    }

    UUID stockOperationId() {
        return latest == null ? null : latest.stockOperationId();
    }
}
