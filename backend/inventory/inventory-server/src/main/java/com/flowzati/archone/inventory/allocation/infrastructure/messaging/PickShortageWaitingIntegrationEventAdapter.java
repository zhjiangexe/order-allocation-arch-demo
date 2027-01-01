package com.flowzati.archone.inventory.allocation.infrastructure.messaging;

import com.flowzati.archone.contracts.inventory.v1.InventoryEventDestinations;
import com.flowzati.archone.contracts.inventory.v1.PickShortageWaitingIntegrationEvent;
import com.flowzati.archone.contracts.ordering.v1.OrderingAggregateTypes;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inventory.allocation.application.event.PickShortageWaiting;
import com.flowzati.archone.inventory.allocation.application.port.PickShortageWaitingPublisher;
import com.flowzati.archone.inventory.movement.domain.enums.MovementSourceType;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEventPublication;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.messaging.events.PublicationTarget;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** 告訴出貨模組：缺的數量別格也沒有，要等補貨。 */
@Component
public class PickShortageWaitingIntegrationEventAdapter implements PickShortageWaitingPublisher {

    private final IntegrationEventPublisher integrationEventPublisher;

    public PickShortageWaitingIntegrationEventAdapter(IntegrationEventPublisher integrationEventPublisher) {
        this.integrationEventPublisher = integrationEventPublisher;
    }

    @Override
    public void publish(PickShortageWaiting event) {
        if (event.source().sourceType() != MovementSourceType.ORDER) {
            return;
        }
        UUID orderId = UUID.fromString(event.source().sourceId());
        integrationEventPublisher.publish(new IntegrationEventPublication(
                new PickShortageWaitingIntegrationEvent(
                        IdGenerator.nextId(),
                        event.pickTaskId(),
                        event.stockOperationId(),
                        orderId,
                        event.reportedAt()),
                new AggregateReference(OrderingAggregateTypes.ORDER, orderId.toString()),
                new PublicationTarget(InventoryEventDestinations.ALLOCATION_EVENTS, orderId.toString()),
                event.reportedAt()));
    }
}
