package com.flowzati.archone.fulfillment.application.usecase;

import com.flowzati.archone.fulfillment.application.enums.CancellationProcessState;
import com.flowzati.archone.fulfillment.application.event.OrderingCancellationRequested;
import com.flowzati.archone.fulfillment.application.invocation.OutboundCancellationOutcomeCommand;
import com.flowzati.archone.fulfillment.application.port.OrderingCancellationRequestedPublisher;
import com.flowzati.archone.fulfillment.application.state.CancellationProcess;
import com.flowzati.archone.fulfillment.application.store.CancellationProcessStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HandleOutboundCancellationOutcomeUsecase {
    private final CancellationProcessStore store;
    private final OrderingCancellationRequestedPublisher publisher;

    public HandleOutboundCancellationOutcomeUsecase(
            CancellationProcessStore store, OrderingCancellationRequestedPublisher publisher) {
        this.store = store;
        this.publisher = publisher;
    }

    @Transactional
    public void handle(OutboundCancellationOutcomeCommand command) {
        CancellationProcess process = store.lock(command.requestId())
                .orElseThrow(() -> new IllegalStateException("Cancellation process not found: " + command.requestId()));
        process.onOutboundOutcome(command).ifPresent(next -> {
            store.recordOutboundOutcome(process.requestId(), next, command.outcome());
            if (next == CancellationProcessState.WAITING_ORDERING) {
                publisher.publish(new OrderingCancellationRequested(
                        process.requestId(), process.orderId(), process.requestedAt(), process.reason()));
            }
        });
    }
}
