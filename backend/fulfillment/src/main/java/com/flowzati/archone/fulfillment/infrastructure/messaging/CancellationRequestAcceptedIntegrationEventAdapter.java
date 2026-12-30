package com.flowzati.archone.fulfillment.infrastructure.messaging;

import com.flowzati.archone.contracts.fulfillment.v1.FulfillmentAggregateTypes;
import com.flowzati.archone.contracts.fulfillment.v1.FulfillmentEventDestinations;
import com.flowzati.archone.contracts.fulfillment.v1.OutboundCancellationRequestedIntegrationEvent;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.fulfillment.application.event.CancellationRequestAccepted;
import com.flowzati.archone.fulfillment.application.port.CancellationRequestAcceptedPublisher;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.messaging.events.PublicationTarget;
import org.springframework.stereotype.Component;

@Component
public class CancellationRequestAcceptedIntegrationEventAdapter implements CancellationRequestAcceptedPublisher {

    private final IntegrationEventPublisher integrationEventPublisher;

    public CancellationRequestAcceptedIntegrationEventAdapter(IntegrationEventPublisher integrationEventPublisher) {
        this.integrationEventPublisher = integrationEventPublisher;
    }

    @Override
    public void publish(CancellationRequestAccepted event) {
        integrationEventPublisher.publish(
                new OutboundCancellationRequestedIntegrationEvent(
                        IdGenerator.nextId(), event.requestId(), event.orderId(), event.requestedAt(), event.reason()),
                new AggregateReference(
                        FulfillmentAggregateTypes.ORDER_CANCELLATION_REQUEST,
                        event.requestId().toString()),
                new PublicationTarget(
                        FulfillmentEventDestinations.CANCELLATION_REQUESTS,
                        event.orderId().toString()),
                event.requestedAt());
    }
}
