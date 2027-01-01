package com.flowzati.archone.orchestration.runtime.workflow.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.ReservedStockMove;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.StockReservedInput;
import com.flowzati.archone.orchestration.contract.workflow.order.result.OrderFulfillmentAllocationState;
import io.temporal.failure.ApplicationFailure;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StockReservationStateTest {

    private static final Instant RESERVED_AT = Instant.parse("2026-08-24T10:00:00Z");
    private static final UUID OPERATION_ID = IdGenerator.nextId();
    private static final StockReservedInput FIRST = reservation(OPERATION_ID, RESERVED_AT, 50);
    private static final StockReservedInput LATER = reservation(OPERATION_ID, RESERVED_AT.plusSeconds(60), 50);

    private final StockReservationState state = new StockReservationState();

    @Test
    void movesFromNotRequestedToCommitted() {
        assertThat(state.state()).isEqualTo(OrderFulfillmentAllocationState.NOT_REQUESTED);
        assertThat(state.stockOperationId()).isNull();

        state.markRequested();
        assertThat(state.state()).isEqualTo(OrderFulfillmentAllocationState.REQUESTED);

        state.recordReserved(FIRST);
        assertThat(state.state()).isEqualTo(OrderFulfillmentAllocationState.COMMITTED);
        assertThat(state.latest()).isSameAs(FIRST);
        assertThat(state.stockOperationId()).isEqualTo(OPERATION_ID);
    }

    @Test
    void ignoresAnIdenticalReplay() {
        state.recordReserved(FIRST);
        state.recordReserved(reservationCopy());

        assertThat(state.latest()).isSameAs(FIRST);
    }

    @Test
    void rejectsConflictingFacts() {
        state.recordReserved(FIRST);

        for (StockReservedInput conflict : List.of(
                reservation(IdGenerator.nextId(), RESERVED_AT.plusSeconds(1), 50),
                reservation(OPERATION_ID, RESERVED_AT, 80))) {
            assertThatThrownBy(() -> state.recordReserved(conflict))
                    .isInstanceOf(ApplicationFailure.class)
                    .hasMessageContaining("conflicting stock reservation facts");
        }
        assertThat(state.latest()).isSameAs(FIRST);
    }

    @Test
    void waitsAgainAfterTheReservationIsLost() {
        state.markRequested();
        state.recordReserved(FIRST);
        state.markLost(FIRST.reservedAt());
        assertThat(state.isReserved()).isFalse();
        assertThat(state.state()).isEqualTo(OrderFulfillmentAllocationState.REQUESTED);

        state.recordReserved(reservationCopy());
        assertThat(state.isReserved()).isFalse();

        state.recordReserved(LATER);
        assertThat(state.isReserved()).isTrue();
        assertThat(state.latest()).isSameAs(LATER);
    }

    @Test
    void keepsALaterReservationThatArrivedBeforeTheLossWasKnown() {
        state.recordReserved(FIRST);
        state.recordReserved(LATER);
        state.markLost(FIRST.reservedAt());

        assertThat(state.isReserved()).isTrue();
        state.recordReserved(FIRST);
        assertThat(state.latest()).isSameAs(LATER);
    }

    private static StockReservedInput reservationCopy() {
        return new StockReservedInput(
                FIRST.stockOperationId(),
                FIRST.orderId(),
                FIRST.ownerId(),
                FIRST.facilityId(),
                FIRST.moves(),
                FIRST.dispatchBy(),
                FIRST.releasePriority(),
                FIRST.reservedAt());
    }

    private static StockReservedInput reservation(UUID stockOperationId, Instant reservedAt, int priority) {
        UUID id = new UUID(0, 1);
        return new StockReservedInput(
                stockOperationId,
                id,
                id,
                id,
                List.of(new ReservedStockMove(id, id, "SKU-1", 1)),
                RESERVED_AT.plusSeconds(7200),
                priority,
                reservedAt);
    }
}
