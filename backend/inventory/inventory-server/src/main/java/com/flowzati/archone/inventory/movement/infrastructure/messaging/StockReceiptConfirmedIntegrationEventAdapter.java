package com.flowzati.archone.inventory.movement.infrastructure.messaging;

import com.flowzati.archone.contracts.inventory.v1.InventoryAggregateTypes;
import com.flowzati.archone.contracts.inventory.v1.InventoryEventDestinations;
import com.flowzati.archone.contracts.inventory.v1.StockReceiptConfirmedIntegrationEvent;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inventory.movement.application.event.StockReceiptConfirmed;
import com.flowzati.archone.inventory.movement.application.port.StockReceiptConfirmedPublisher;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.messaging.events.PublicationTarget;
import org.springframework.stereotype.Component;

/** 將收貨結果轉成對外事件；同一筆收貨的回報使用相同 partition key。 */
@Component
public class StockReceiptConfirmedIntegrationEventAdapter implements StockReceiptConfirmedPublisher {

    private final IntegrationEventPublisher integrationEventPublisher;

    public StockReceiptConfirmedIntegrationEventAdapter(IntegrationEventPublisher integrationEventPublisher) {
        this.integrationEventPublisher = integrationEventPublisher;
    }

    @Override
    public void publish(StockReceiptConfirmed event) {
        String receiptId = event.receiptId().toString();
        integrationEventPublisher.publish(
                new StockReceiptConfirmedIntegrationEvent(
                        IdGenerator.nextId(),
                        event.receiptId(),
                        event.ownerId(),
                        event.facilityId(),
                        event.locationId(),
                        event.sku(),
                        event.quantity()),
                new AggregateReference(InventoryAggregateTypes.STOCK_RECEIPT, receiptId),
                new PublicationTarget(InventoryEventDestinations.STOCK_RECEIPT_EVENTS, receiptId),
                event.reportedAt());
    }
}
