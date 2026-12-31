package com.flowzati.archone.outbound.shipment.infrastructure.messaging;

import com.flowzati.archone.contracts.outbound.v1.OutboundAggregateTypes;
import com.flowzati.archone.contracts.outbound.v1.OutboundEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.ShipmentHandedOverIntegrationEvent;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.messaging.events.PublicationTarget;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentHandedOver;
import com.flowzati.archone.outbound.shipment.application.port.ShipmentHandedOverPublisher;
import org.springframework.stereotype.Component;

/** Adapts the Outbound custody-transfer fact to the public fulfillment handover contract. */
@Component
public class ShipmentHandedOverIntegrationEventAdapter implements ShipmentHandedOverPublisher {

    private final IntegrationEventPublisher integrationEventPublisher;

    public ShipmentHandedOverIntegrationEventAdapter(IntegrationEventPublisher integrationEventPublisher) {
        this.integrationEventPublisher = integrationEventPublisher;
    }

    @Override
    public void publish(ShipmentHandedOver event) {
        integrationEventPublisher.publish(
                new ShipmentHandedOverIntegrationEvent(
                        IdGenerator.nextId(),
                        event.shipmentId(),
                        event.stockOperationId(),
                        event.orderId(),
                        event.movementIds(),
                        event.handedOverAt()),
                new AggregateReference(
                        OutboundAggregateTypes.SHIPMENT, event.shipmentId().toString()),
                new PublicationTarget(
                        OutboundEventDestinations.HANDOVER_EVENTS,
                        event.orderId().toString()),
                event.handedOverAt());
    }
}
