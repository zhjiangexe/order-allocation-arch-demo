package com.flowzati.archone.outbound.shipment.infrastructure.messaging;

import com.flowzati.archone.contracts.fulfillment.v1.FulfillmentAggregateTypes;
import com.flowzati.archone.contracts.outbound.v1.OutboundCancellationRequestResolvedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.OutboundEventDestinations;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.messaging.events.PublicationTarget;
import com.flowzati.archone.outbound.shipment.application.event.OrderShipmentCancellationResolved;
import com.flowzati.archone.outbound.shipment.application.port.OrderShipmentCancellationResolvedPublisher;
import org.springframework.stereotype.Component;

@Component
public class OutboundCancellationRequestResolvedIntegrationEventAdapter
        implements OrderShipmentCancellationResolvedPublisher {

    private final IntegrationEventPublisher integrationEventPublisher;

    public OutboundCancellationRequestResolvedIntegrationEventAdapter(
            IntegrationEventPublisher integrationEventPublisher) {
        this.integrationEventPublisher = integrationEventPublisher;
    }

    @Override
    public void publish(OrderShipmentCancellationResolved event) {
        integrationEventPublisher.publish(
                new OutboundCancellationRequestResolvedIntegrationEvent(
                        IdGenerator.nextId(),
                        event.requestId(),
                        event.orderId(),
                        event.requestedAt(),
                        event.reason(),
                        OutboundCancellationRequestResolvedIntegrationEvent.Outcome.valueOf(
                                event.outcome().name())),
                new AggregateReference(
                        FulfillmentAggregateTypes.ORDER_CANCELLATION_REQUEST,
                        event.requestId().toString()),
                new PublicationTarget(
                        OutboundEventDestinations.SHIPMENT_EVENTS,
                        event.orderId().toString()),
                event.requestedAt());
    }
}
