package com.flowzati.archone.fulfillment.application.state;

import com.flowzati.archone.fulfillment.application.enums.CancellationProcessState;
import com.flowzati.archone.fulfillment.application.enums.OrderingCancellationOutcome;
import com.flowzati.archone.fulfillment.application.enums.OutboundCancellationOutcome;
import com.flowzati.archone.fulfillment.application.invocation.FulfillmentCancellationCommand;
import com.flowzati.archone.fulfillment.application.invocation.OrderingCancellationOutcomeCommand;
import com.flowzati.archone.fulfillment.application.invocation.OutboundCancellationOutcomeCommand;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

public record CancellationProcess(
        UUID requestId,
        UUID orderId,
        Instant requestedAt,
        String reason,
        CancellationProcessState state,
        OutboundCancellationOutcome outboundOutcome,
        OrderingCancellationOutcome orderingOutcome) {

    public CancellationProcess(
            UUID requestId, UUID orderId, Instant requestedAt, String reason, CancellationProcessState state) {
        this(requestId, orderId, requestedAt, reason, state, null, null);
    }

    public boolean sameRequest(FulfillmentCancellationCommand command) {
        return requestId.equals(command.requestId())
                && orderId.equals(command.orderId())
                && sameTime(requestedAt, command.requestedAt())
                && reason.equals(command.reason());
    }

    public Optional<CancellationProcessState> onOutboundOutcome(OutboundCancellationOutcomeCommand command) {
        if (!requestId.equals(command.requestId())
                || !orderId.equals(command.orderId())
                || !sameTime(requestedAt, command.requestedAt())
                || !reason.equals(command.reason())) {
            throw new IllegalStateException("Outbound cancellation result does not match request: " + requestId);
        }
        if (outboundOutcome != null) {
            if (outboundOutcome == command.outcome()) {
                return Optional.empty();
            }
            throw new IllegalStateException("Contradictory Outbound cancellation result: " + requestId);
        }
        if (state != CancellationProcessState.WAITING_OUTBOUND) {
            throw new IllegalStateException("Unexpected Outbound cancellation result: " + requestId);
        }
        return Optional.of(
                switch (command.outcome()) {
                    case SHIPMENT_CANCELLED, NO_SHIPMENT -> CancellationProcessState.WAITING_ORDERING;
                    case REJECTED -> CancellationProcessState.REJECTED;
                    case MULTIPLE_SHIPMENTS -> CancellationProcessState.CONFLICT;
                });
    }

    public Optional<CancellationProcessState> onOrderingOutcome(OrderingCancellationOutcomeCommand command) {
        if (!requestId.equals(command.requestId()) || !orderId.equals(command.orderId())) {
            throw new IllegalStateException("Ordering cancellation result does not match request: " + requestId);
        }
        if (orderingOutcome != null) {
            if (orderingOutcome == command.outcome()) {
                return Optional.empty();
            }
            throw new IllegalStateException("Contradictory Ordering cancellation result: " + requestId);
        }
        if (state != CancellationProcessState.WAITING_ORDERING) {
            throw new IllegalStateException("Unexpected Ordering cancellation result: " + requestId);
        }
        return Optional.of(
                switch (command.outcome()) {
                    case SUCCEEDED -> CancellationProcessState.COMPLETED;
                    case REJECTED -> CancellationProcessState.CONFLICT;
                });
    }

    private static boolean sameTime(Instant left, Instant right) {
        return left.truncatedTo(ChronoUnit.MICROS).equals(right.truncatedTo(ChronoUnit.MICROS));
    }
}
