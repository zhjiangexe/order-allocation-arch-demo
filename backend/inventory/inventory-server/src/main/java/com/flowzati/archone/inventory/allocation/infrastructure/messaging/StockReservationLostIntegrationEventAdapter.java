package com.flowzati.archone.inventory.allocation.infrastructure.messaging;

import com.flowzati.archone.contracts.inventory.v1.InventoryEventDestinations;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservationLostIntegrationEvent;
import com.flowzati.archone.contracts.ordering.v1.OrderingAggregateTypes;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inventory.allocation.application.event.StockReservationLost;
import com.flowzati.archone.inventory.allocation.application.port.StockReservationLostPublisher;
import com.flowzati.archone.inventory.movement.domain.enums.MovementSourceType;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEventPublication;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.messaging.events.PublicationTarget;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** 只有訂單來源的作業需要通知其他模組。 */
@Component
public class StockReservationLostIntegrationEventAdapter implements StockReservationLostPublisher {

    private final IntegrationEventPublisher integrationEventPublisher;

    public StockReservationLostIntegrationEventAdapter(IntegrationEventPublisher integrationEventPublisher) {
        this.integrationEventPublisher = integrationEventPublisher;
    }

    @Override
    public void publish(StockReservationLost event) {
        if (event.source().sourceType() != MovementSourceType.ORDER) {
            return;
        }
        UUID orderId = UUID.fromString(event.source().sourceId());
        integrationEventPublisher.publish(new IntegrationEventPublication(
                new OrderStockReservationLostIntegrationEvent(
                        IdGenerator.nextId(), event.stockOperationId(), orderId, event.lostAt()),
                new AggregateReference(OrderingAggregateTypes.ORDER, orderId.toString()),
                new PublicationTarget(InventoryEventDestinations.ALLOCATION_EVENTS, orderId.toString()),
                event.lostAt()));
    }
}
