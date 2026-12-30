package com.flowzati.archone.ordering.infrastructure.messaging;

import com.flowzati.archone.contracts.fulfillment.v1.FulfillmentAggregateTypes;
import com.flowzati.archone.contracts.ordering.v1.OrderingCancellationRequestResolvedIntegrationEvent;
import com.flowzati.archone.contracts.ordering.v1.OrderingEventDestinations;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.messaging.events.PublicationTarget;
import com.flowzati.archone.ordering.application.event.OrderCancellationResolved;
import com.flowzati.archone.ordering.application.port.OrderCancellationResolvedPublisher;
import org.springframework.stereotype.Component;

@Component
public class OrderingCancellationRequestResolvedIntegrationEventAdapter implements OrderCancellationResolvedPublisher {
    private final IntegrationEventPublisher publisher;

    public OrderingCancellationRequestResolvedIntegrationEventAdapter(IntegrationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public void publish(OrderCancellationResolved event) {
        var outcome = switch (event.status()) {
            case CANCELLED -> OrderingCancellationRequestResolvedIntegrationEvent.Outcome.CANCELLED;
            case ALREADY_CANCELLED -> OrderingCancellationRequestResolvedIntegrationEvent.Outcome.ALREADY_CANCELLED;
            case REJECTED -> OrderingCancellationRequestResolvedIntegrationEvent.Outcome.REJECTED;
        };
        publisher.publish(
                new OrderingCancellationRequestResolvedIntegrationEvent(
                        IdGenerator.nextId(), event.requestId(), event.orderId(), outcome),
                new AggregateReference(
                        FulfillmentAggregateTypes.ORDER_CANCELLATION_REQUEST,
                        event.requestId().toString()),
                new PublicationTarget(
                        OrderingEventDestinations.CANCELLATION_RESULTS,
                        event.orderId().toString()),
                event.resolvedAt());
    }
}
