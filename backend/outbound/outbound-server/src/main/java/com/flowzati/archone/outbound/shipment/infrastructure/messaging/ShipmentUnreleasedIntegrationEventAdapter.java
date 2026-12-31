package com.flowzati.archone.outbound.shipment.infrastructure.messaging;

import com.flowzati.archone.contracts.outbound.v1.OutboundAggregateTypes;
import com.flowzati.archone.contracts.outbound.v1.OutboundEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.ShipmentUnreleasedIntegrationEvent;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.messaging.events.PublicationTarget;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentUnreleased;
import com.flowzati.archone.outbound.shipment.application.port.ShipmentUnreleasedPublisher;
import org.springframework.stereotype.Component;

/** 把「出貨單已收回」轉成對外事件；與「已放行」用同一個 key，下游會依發生順序收到。 */
@Component
public class ShipmentUnreleasedIntegrationEventAdapter implements ShipmentUnreleasedPublisher {

    private final IntegrationEventPublisher integrationEventPublisher;

    public ShipmentUnreleasedIntegrationEventAdapter(IntegrationEventPublisher integrationEventPublisher) {
        this.integrationEventPublisher = integrationEventPublisher;
    }

    @Override
    public void publish(ShipmentUnreleased event) {
        integrationEventPublisher.publish(
                new ShipmentUnreleasedIntegrationEvent(
                        IdGenerator.nextId(),
                        event.shipmentId(),
                        event.stockOperationId(),
                        event.orderId(),
                        event.waveId(),
                        event.unreleasedAt()),
                new AggregateReference(
                        OutboundAggregateTypes.SHIPMENT, event.shipmentId().toString()),
                new PublicationTarget(
                        OutboundEventDestinations.SHIPMENT_EVENTS,
                        event.orderId().toString()),
                event.unreleasedAt());
    }
}
