package com.flowzati.archone.fulfillment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.fulfillment.application.enums.CancellationProcessState;
import com.flowzati.archone.fulfillment.application.enums.OrderingCancellationOutcome;
import com.flowzati.archone.fulfillment.application.enums.OutboundCancellationOutcome;
import com.flowzati.archone.fulfillment.application.invocation.OrderingCancellationOutcomeCommand;
import com.flowzati.archone.fulfillment.application.invocation.OutboundCancellationOutcomeCommand;
import com.flowzati.archone.fulfillment.application.state.CancellationProcess;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CancellationProcessTest {
    private final UUID requestId = IdGenerator.nextId();
    private final UUID orderId = IdGenerator.nextId();
    private final Instant requestedAt = Instant.parse("2026-09-20T10:00:00Z");

    @Test
    void outboundOutcomesDetermineTheNextProcessState() {
        assertThat(process(CancellationProcessState.WAITING_OUTBOUND, null, null)
                        .onOutboundOutcome(outbound(OutboundCancellationOutcome.NO_SHIPMENT)))
                .contains(CancellationProcessState.WAITING_ORDERING);
        assertThat(process(CancellationProcessState.WAITING_OUTBOUND, null, null)
                        .onOutboundOutcome(outbound(OutboundCancellationOutcome.REJECTED)))
                .contains(CancellationProcessState.REJECTED);
        assertThat(process(CancellationProcessState.WAITING_OUTBOUND, null, null)
                        .onOutboundOutcome(outbound(OutboundCancellationOutcome.MULTIPLE_SHIPMENTS)))
                .contains(CancellationProcessState.CONFLICT);
    }

    @Test
    void repeatedOutboundOutcomeIsIgnoredButContradictoryOutcomeFails() {
        CancellationProcess process =
                process(CancellationProcessState.WAITING_ORDERING, OutboundCancellationOutcome.NO_SHIPMENT, null);
        assertThat(process.onOutboundOutcome(outbound(OutboundCancellationOutcome.NO_SHIPMENT)))
                .isEmpty();
        assertThatThrownBy(() -> process.onOutboundOutcome(outbound(OutboundCancellationOutcome.SHIPMENT_CANCELLED)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Contradictory Outbound");
    }

    @Test
    void mismatchedOutboundPayloadCannotAdvanceProcess() {
        CancellationProcess process = process(CancellationProcessState.WAITING_OUTBOUND, null, null);
        assertThatThrownBy(() -> process.onOutboundOutcome(new OutboundCancellationOutcomeCommand(
                        requestId, orderId, requestedAt, "another reason", OutboundCancellationOutcome.NO_SHIPMENT)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("does not match request");
    }

    @Test
    void orderingOutcomeCompletesOrConflicts() {
        CancellationProcess process =
                process(CancellationProcessState.WAITING_ORDERING, OutboundCancellationOutcome.NO_SHIPMENT, null);
        assertThat(process.onOrderingOutcome(ordering(OrderingCancellationOutcome.SUCCEEDED)))
                .contains(CancellationProcessState.COMPLETED);
        assertThat(process.onOrderingOutcome(ordering(OrderingCancellationOutcome.REJECTED)))
                .contains(CancellationProcessState.CONFLICT);
    }

    @Test
    void repeatedOrderingOutcomeIsIgnoredButContradictoryOutcomeFails() {
        CancellationProcess process = process(
                CancellationProcessState.COMPLETED,
                OutboundCancellationOutcome.NO_SHIPMENT,
                OrderingCancellationOutcome.SUCCEEDED);
        assertThat(process.onOrderingOutcome(ordering(OrderingCancellationOutcome.SUCCEEDED)))
                .isEmpty();
        assertThatThrownBy(() -> process.onOrderingOutcome(ordering(OrderingCancellationOutcome.REJECTED)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Contradictory Ordering");
    }

    private OutboundCancellationOutcomeCommand outbound(OutboundCancellationOutcome outcome) {
        return new OutboundCancellationOutcomeCommand(requestId, orderId, requestedAt, "customer request", outcome);
    }

    private OrderingCancellationOutcomeCommand ordering(OrderingCancellationOutcome outcome) {
        return new OrderingCancellationOutcomeCommand(requestId, orderId, outcome);
    }

    private CancellationProcess process(
            CancellationProcessState state,
            OutboundCancellationOutcome outboundOutcome,
            OrderingCancellationOutcome orderingOutcome) {
        return new CancellationProcess(
                requestId, orderId, requestedAt, "customer request", state, outboundOutcome, orderingOutcome);
    }
}
