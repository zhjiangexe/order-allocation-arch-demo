package com.flowzati.archone.fulfillment.application;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.fulfillment.application.enums.CancellationProcessState;
import com.flowzati.archone.fulfillment.application.enums.OrderingCancellationOutcome;
import com.flowzati.archone.fulfillment.application.enums.OutboundCancellationOutcome;
import com.flowzati.archone.fulfillment.application.event.OrderingCancellationRequested;
import com.flowzati.archone.fulfillment.application.invocation.OrderingCancellationOutcomeCommand;
import com.flowzati.archone.fulfillment.application.invocation.OutboundCancellationOutcomeCommand;
import com.flowzati.archone.fulfillment.application.port.OrderingCancellationRequestedPublisher;
import com.flowzati.archone.fulfillment.application.state.CancellationProcess;
import com.flowzati.archone.fulfillment.application.store.CancellationProcessStore;
import com.flowzati.archone.fulfillment.application.usecase.HandleOutboundCancellationOutcomeUsecase;
import com.flowzati.archone.fulfillment.application.usecase.RecordOrderingCancellationOutcomeUsecase;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RecordCancellationOutcomeUsecaseTest {
    private final UUID requestId = IdGenerator.nextId();
    private final UUID orderId = IdGenerator.nextId();
    private final Instant requestedAt = Instant.parse("2026-09-20T10:00:00Z");
    private final CancellationProcessStore store = mock(CancellationProcessStore.class);
    private final OrderingCancellationRequestedPublisher publisher = mock(OrderingCancellationRequestedPublisher.class);

    @Test
    void outboundSuccessPersistsOutcomeAndPublishesOrderingCommand() {
        when(store.lock(requestId))
                .thenReturn(Optional.of(process(CancellationProcessState.WAITING_OUTBOUND, null, null)));
        var command = outbound(OutboundCancellationOutcome.NO_SHIPMENT);
        new HandleOutboundCancellationOutcomeUsecase(store, publisher).handle(command);
        verify(store).recordOutboundOutcome(requestId, CancellationProcessState.WAITING_ORDERING, command.outcome());
        verify(publisher)
                .publish(new OrderingCancellationRequested(requestId, orderId, requestedAt, "customer request"));
    }

    @Test
    void outboundRejectionEndsProcessWithoutOrderingCommand() {
        when(store.lock(requestId))
                .thenReturn(Optional.of(process(CancellationProcessState.WAITING_OUTBOUND, null, null)));
        var command = outbound(OutboundCancellationOutcome.REJECTED);
        new HandleOutboundCancellationOutcomeUsecase(store, publisher).handle(command);
        verify(store).recordOutboundOutcome(requestId, CancellationProcessState.REJECTED, command.outcome());
        verifyNoInteractions(publisher);
    }

    @Test
    void duplicateOutboundOutcomeDoesNotPublishAgain() {
        when(store.lock(requestId))
                .thenReturn(Optional.of(process(
                        CancellationProcessState.WAITING_ORDERING, OutboundCancellationOutcome.NO_SHIPMENT, null)));
        new HandleOutboundCancellationOutcomeUsecase(store, publisher)
                .handle(outbound(OutboundCancellationOutcome.NO_SHIPMENT));
        verifyNoInteractions(publisher);
        org.mockito.Mockito.verify(store, org.mockito.Mockito.never())
                .recordOutboundOutcome(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any());
    }

    @Test
    void orderingSuccessPersistsOutcome() {
        when(store.lock(requestId))
                .thenReturn(Optional.of(process(
                        CancellationProcessState.WAITING_ORDERING, OutboundCancellationOutcome.NO_SHIPMENT, null)));
        var command = new OrderingCancellationOutcomeCommand(requestId, orderId, OrderingCancellationOutcome.SUCCEEDED);
        new RecordOrderingCancellationOutcomeUsecase(store).record(command);
        verify(store).recordOrderingOutcome(requestId, CancellationProcessState.COMPLETED, command.outcome());
    }

    @Test
    void duplicateOrderingSuccessDoesNotWriteAgain() {
        when(store.lock(requestId))
                .thenReturn(Optional.of(process(
                        CancellationProcessState.COMPLETED,
                        OutboundCancellationOutcome.NO_SHIPMENT,
                        OrderingCancellationOutcome.SUCCEEDED)));
        new RecordOrderingCancellationOutcomeUsecase(store)
                .record(new OrderingCancellationOutcomeCommand(
                        requestId, orderId, OrderingCancellationOutcome.SUCCEEDED));
        org.mockito.Mockito.verify(store, org.mockito.Mockito.never())
                .recordOrderingOutcome(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any());
    }

    private OutboundCancellationOutcomeCommand outbound(OutboundCancellationOutcome outcome) {
        return new OutboundCancellationOutcomeCommand(requestId, orderId, requestedAt, "customer request", outcome);
    }

    private CancellationProcess process(
            CancellationProcessState state,
            OutboundCancellationOutcome outboundOutcome,
            OrderingCancellationOutcome orderingOutcome) {
        return new CancellationProcess(
                requestId, orderId, requestedAt, "customer request", state, outboundOutcome, orderingOutcome);
    }
}
