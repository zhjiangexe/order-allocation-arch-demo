package com.flowzati.archone.inventory.allocation.infrastructure.messaging;

import com.flowzati.archone.contracts.inventory.v1.InventoryEventDestinations;
import com.flowzati.archone.contracts.inventory.v1.PickShortageReassignedIntegrationEvent;
import com.flowzati.archone.contracts.ordering.v1.OrderingAggregateTypes;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inventory.allocation.application.event.PickShortageReassigned;
import com.flowzati.archone.inventory.allocation.application.port.PickShortageReassignedPublisher;
import com.flowzati.archone.inventory.movement.domain.enums.MovementSourceType;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEventPublication;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.messaging.events.PublicationTarget;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** 告訴出貨模組：缺的數量改到哪些儲位拿。 */
@Component
public class PickShortageReassignedIntegrationEventAdapter implements PickShortageReassignedPublisher {

    private final IntegrationEventPublisher integrationEventPublisher;

    public PickShortageReassignedIntegrationEventAdapter(IntegrationEventPublisher integrationEventPublisher) {
        this.integrationEventPublisher = integrationEventPublisher;
    }

    @Override
    public void publish(PickShortageReassigned event) {
        if (event.source().sourceType() != MovementSourceType.ORDER) {
            return;
        }
        UUID orderId = UUID.fromString(event.source().sourceId());
        integrationEventPublisher.publish(new IntegrationEventPublication(
                new PickShortageReassignedIntegrationEvent(
                        IdGenerator.nextId(),
                        event.pickTaskId(),
                        event.stockOperationId(),
                        orderId,
                        event.picks().stream()
                                .map(pick -> new PickShortageReassignedIntegrationEvent.Pick(
                                        pick.locationId(), pick.quantity(), pick.expiryDate(), pick.mixedExpiry()))
                                .toList(),
                        event.reassignedAt()),
                new AggregateReference(OrderingAggregateTypes.ORDER, orderId.toString()),
                new PublicationTarget(InventoryEventDestinations.ALLOCATION_EVENTS, orderId.toString()),
                event.reassignedAt()));
    }
}
