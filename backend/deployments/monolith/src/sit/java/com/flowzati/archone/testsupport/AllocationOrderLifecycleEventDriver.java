package com.flowzati.archone.testsupport;

import com.flowzati.archone.contracts.ordering.v1.OrderCancelledIntegrationEvent;
import com.flowzati.archone.contracts.ordering.v1.OrderPlacedIntegrationEvent;
import com.flowzati.archone.contracts.ordering.v1.OrderingAggregateTypes;
import com.flowzati.archone.contracts.ordering.v1.OrderingEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.OutboundEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.PutbackConfirmedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentCancelledIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.UnreturnedGoodsReportedIntegrationEvent;
import com.flowzati.archone.inventory.allocation.entrypoint.messaging.AllocationEventSubscriptions;
import com.flowzati.archone.inventory.movement.entrypoint.messaging.MovementEventSubscriptions;
import com.flowzati.archone.messaging.api.ChannelMapping;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEvent;
import com.flowzati.archone.messaging.events.IntegrationEventMessageMapper;
import com.flowzati.archone.messaging.events.IntegrationEventNameMapping;
import com.flowzati.archone.messaging.events.IntegrationEventPublication;
import com.flowzati.archone.messaging.events.IntegrationEventSerializer;
import com.flowzati.archone.messaging.events.PublicationTarget;
import com.flowzati.archone.messaging.testsupport.ControllableMessageConsumerImplementation;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Drives the production order-lifecycle typed chain without starting Kafka in PostgreSQL SITs.
 *
 * <p>Business transaction SITs start from the canonical message envelope. Physical Kafka record
 * mapping and serialized-header restoration belong to the dedicated dispatcher equivalence SIT.
 */
@Component
public class AllocationOrderLifecycleEventDriver {

    private final IntegrationEventMessageMapper messageMapper;
    private final ControllableMessageConsumerImplementation transport;
    private final ChannelMapping channelMapping;

    public AllocationOrderLifecycleEventDriver(
            IntegrationEventSerializer serializer,
            IntegrationEventNameMapping nameMapping,
            ChannelMapping channelMapping,
            ControllableMessageConsumerImplementation transport) {
        this.messageMapper = new IntegrationEventMessageMapper(serializer, nameMapping);
        this.transport = transport;
        this.channelMapping = channelMapping;
    }

    public void consume(OrderPlacedIntegrationEvent event) {
        emit(
                event,
                AllocationEventSubscriptions.ORDER_PLACEMENT,
                OrderingEventDestinations.ORDER_EVENTS,
                event.getOrderId(),
                event.getReceivedAt());
    }

    public void consume(OrderCancelledIntegrationEvent event) {
        emit(
                event,
                MovementEventSubscriptions.ORDER_CANCELLATIONS,
                OrderingEventDestinations.ORDER_EVENTS,
                event.getOrderId(),
                event.getCancelledAt());
    }

    public void consume(ShipmentCancelledIntegrationEvent event) {
        emit(
                event,
                MovementEventSubscriptions.SHIPMENT_CANCELLATIONS,
                OutboundEventDestinations.SHIPMENT_EVENTS,
                event.getOrderId(),
                event.getCancelledAt());
    }

    public void consume(PutbackConfirmedIntegrationEvent event) {
        emit(
                event,
                MovementEventSubscriptions.SHIPMENT_CANCELLATIONS,
                OutboundEventDestinations.SHIPMENT_EVENTS,
                event.getOrderId(),
                event.getPutBackAt());
    }

    public void consume(UnreturnedGoodsReportedIntegrationEvent event) {
        emit(
                event,
                MovementEventSubscriptions.SHIPMENT_CANCELLATIONS,
                OutboundEventDestinations.SHIPMENT_EVENTS,
                event.getOrderId(),
                event.getReportedAt());
    }

    private void emit(
            IntegrationEvent event, String subscriberId, String destination, UUID orderId, Instant occurredAt) {
        IntegrationEventPublication publication = new IntegrationEventPublication(
                event,
                new AggregateReference(OrderingAggregateTypes.ORDER, orderId.toString()),
                new PublicationTarget(destination, orderId.toString()),
                occurredAt);
        transport.emit(subscriberId, channelMapping.transform(destination), messageMapper.toMessage(publication), 1);
    }
}
