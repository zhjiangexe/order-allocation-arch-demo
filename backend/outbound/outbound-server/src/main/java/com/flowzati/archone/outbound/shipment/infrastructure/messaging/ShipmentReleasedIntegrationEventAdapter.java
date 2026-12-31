package com.flowzati.archone.outbound.shipment.infrastructure.messaging;

import com.flowzati.archone.contracts.outbound.v1.OutboundAggregateTypes;
import com.flowzati.archone.contracts.outbound.v1.OutboundEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.ShipmentReleasedIntegrationEvent;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.messaging.events.PublicationTarget;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentReleased;
import com.flowzati.archone.outbound.shipment.application.port.ShipmentReleasedPublisher;
import org.springframework.stereotype.Component;

/** 把「出貨單已放行」轉成對外事件。 */
@Component
public class ShipmentReleasedIntegrationEventAdapter implements ShipmentReleasedPublisher {

    private final IntegrationEventPublisher integrationEventPublisher;

    public ShipmentReleasedIntegrationEventAdapter(IntegrationEventPublisher integrationEventPublisher) {
        this.integrationEventPublisher = integrationEventPublisher;
    }

    @Override
    public void publish(ShipmentReleased event) {
        integrationEventPublisher.publish(
                new ShipmentReleasedIntegrationEvent(
                        IdGenerator.nextId(),
                        event.shipmentId(),
                        event.stockOperationId(),
                        event.orderId(),
                        event.waveId(),
                        event.releasedAt()),
                new AggregateReference(
                        OutboundAggregateTypes.SHIPMENT, event.shipmentId().toString()),
                new PublicationTarget(
                        OutboundEventDestinations.SHIPMENT_EVENTS,
                        event.orderId().toString()),
                event.releasedAt());
    }
}
