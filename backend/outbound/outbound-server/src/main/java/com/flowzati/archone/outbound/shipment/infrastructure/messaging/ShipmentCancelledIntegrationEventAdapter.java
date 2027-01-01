package com.flowzati.archone.outbound.shipment.infrastructure.messaging;

import com.flowzati.archone.contracts.outbound.v1.OutboundAggregateTypes;
import com.flowzati.archone.contracts.outbound.v1.OutboundEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.ShipmentCancelledIntegrationEvent;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.messaging.events.PublicationTarget;
import com.flowzati.archone.outbound.shipment.application.event.ShipmentCancelled;
import com.flowzati.archone.outbound.shipment.application.port.ShipmentCancelledPublisher;
import org.springframework.stereotype.Component;

/** Adapts the Outbound cancellation fact to the public fulfillment cancellation contract. */
@Component
public class ShipmentCancelledIntegrationEventAdapter implements ShipmentCancelledPublisher {

    private final IntegrationEventPublisher integrationEventPublisher;

    public ShipmentCancelledIntegrationEventAdapter(IntegrationEventPublisher integrationEventPublisher) {
        this.integrationEventPublisher = integrationEventPublisher;
    }

    @Override
    public void publish(ShipmentCancelled event) {
        integrationEventPublisher.publish(
                new ShipmentCancelledIntegrationEvent(
                        IdGenerator.nextId(),
                        event.shipmentId(),
                        event.stockOperationId(),
                        event.orderId(),
                        event.cancellationRequestId(),
                        event.cancellationRequestedAt(),
                        event.cancellationReason(),
                        event.cancelledAt(),
                        event.pickedGoods().stream()
                                .map(goods -> new ShipmentCancelledIntegrationEvent.PickedGoods(
                                        goods.pickTaskId(),
                                        goods.moveId(),
                                        goods.sourceLocationId(),
                                        goods.expiryDate(),
                                        goods.quantity()))
                                .toList()),
                new AggregateReference(
                        OutboundAggregateTypes.SHIPMENT, event.shipmentId().toString()),
                new PublicationTarget(
                        OutboundEventDestinations.SHIPMENT_EVENTS,
                        event.orderId().toString()),
                event.cancelledAt());
    }
}
