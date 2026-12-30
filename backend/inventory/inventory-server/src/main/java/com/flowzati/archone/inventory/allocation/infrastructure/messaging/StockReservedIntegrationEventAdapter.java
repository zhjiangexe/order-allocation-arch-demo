package com.flowzati.archone.inventory.allocation.infrastructure.messaging;

import com.flowzati.archone.contracts.inventory.v1.InventoryEventDestinations;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservedIntegrationEvent;
import com.flowzati.archone.contracts.ordering.v1.OrderingAggregateTypes;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inventory.allocation.application.event.StockReserved;
import com.flowzati.archone.inventory.allocation.application.port.StockReservedPublisher;
import com.flowzati.archone.inventory.movement.domain.enums.MovementSourceType;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEventPublication;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.messaging.events.PublicationTarget;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** 只有訂單來源的作業需要通知其他模組。 */
@Component
public class StockReservedIntegrationEventAdapter implements StockReservedPublisher {

    private final IntegrationEventPublisher integrationEventPublisher;

    public StockReservedIntegrationEventAdapter(IntegrationEventPublisher integrationEventPublisher) {
        this.integrationEventPublisher = integrationEventPublisher;
    }

    @Override
    public void publish(StockReserved event) {
        if (event.source().sourceType() != MovementSourceType.ORDER) {
            return;
        }
        UUID orderId = UUID.fromString(event.source().sourceId());
        integrationEventPublisher.publish(new IntegrationEventPublication(
                new OrderStockReservedIntegrationEvent(
                        IdGenerator.nextId(),
                        event.stockOperationId(),
                        orderId,
                        event.ownerId(),
                        event.facilityId(),
                        event.moves().stream()
                                .map(move -> new OrderStockReservedIntegrationEvent.ReservedMove(
                                        UUID.fromString(move.sourceLineId()),
                                        move.moveId(),
                                        move.skuCode(),
                                        move.quantity()))
                                .toList(),
                        event.dispatchBy(),
                        event.releasePriority(),
                        event.reservedAt()),
                new AggregateReference(OrderingAggregateTypes.ORDER, orderId.toString()),
                new PublicationTarget(InventoryEventDestinations.ALLOCATION_EVENTS, orderId.toString()),
                event.reservedAt()));
    }
}
