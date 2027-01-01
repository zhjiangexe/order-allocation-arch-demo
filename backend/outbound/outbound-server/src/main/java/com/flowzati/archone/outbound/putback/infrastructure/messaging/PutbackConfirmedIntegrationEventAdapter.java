package com.flowzati.archone.outbound.putback.infrastructure.messaging;

import com.flowzati.archone.contracts.outbound.v1.OutboundAggregateTypes;
import com.flowzati.archone.contracts.outbound.v1.OutboundEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.PutbackConfirmedIntegrationEvent;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.messaging.events.PublicationTarget;
import com.flowzati.archone.outbound.putback.application.event.PutbackConfirmed;
import com.flowzati.archone.outbound.putback.application.port.PutbackConfirmedPublisher;
import org.springframework.stereotype.Component;

/** 把「已揀的貨放回儲位」轉成對外事件；與出貨單取消送到同一個分割區，庫存才會先收到取消。 */
@Component
public class PutbackConfirmedIntegrationEventAdapter implements PutbackConfirmedPublisher {

    private final IntegrationEventPublisher integrationEventPublisher;

    public PutbackConfirmedIntegrationEventAdapter(IntegrationEventPublisher integrationEventPublisher) {
        this.integrationEventPublisher = integrationEventPublisher;
    }

    @Override
    public void publish(PutbackConfirmed event) {
        integrationEventPublisher.publish(
                new PutbackConfirmedIntegrationEvent(
                        IdGenerator.nextId(),
                        event.putbackId(),
                        event.shipmentId(),
                        event.stockOperationId(),
                        event.orderId(),
                        event.pickTaskId(),
                        event.locationId(),
                        event.quantity(),
                        event.putBackAt(),
                        event.putBackBy()),
                new AggregateReference(
                        OutboundAggregateTypes.SHIPMENT, event.shipmentId().toString()),
                new PublicationTarget(
                        OutboundEventDestinations.SHIPMENT_EVENTS,
                        event.orderId().toString()),
                event.putBackAt());
    }
}
