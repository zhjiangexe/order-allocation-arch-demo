package com.flowzati.archone.inventory.position.receipt.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.flowzati.archone.contracts.inventory.v1.InventoryAggregateTypes;
import com.flowzati.archone.contracts.inventory.v1.InventoryEventDestinations;
import com.flowzati.archone.contracts.inventory.v1.StockReceiptConfirmedIntegrationEvent;
import com.flowzati.archone.inventory.movement.application.event.StockReceiptConfirmed;
import com.flowzati.archone.inventory.movement.infrastructure.messaging.StockReceiptConfirmedIntegrationEventAdapter;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.messaging.events.PublicationTarget;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class StockReceiptConfirmedIntegrationEventAdapterTest {

    @Test
    @DisplayName("回報帶完整收貨內容，並以收貨編號識別與分區")
    void publishesTheReceiptKeyedByItsId() {
        IntegrationEventPublisher publisher = mock(IntegrationEventPublisher.class);
        Instant reportedAt = Instant.parse("2026-08-27T04:00:00Z");
        UUID receiptId = uuid(9);

        new StockReceiptConfirmedIntegrationEventAdapter(publisher)
                .publish(new StockReceiptConfirmed(receiptId, uuid(1), uuid(2), uuid(3), "SKU-A", 10, reportedAt));

        ArgumentCaptor<StockReceiptConfirmedIntegrationEvent> event =
                ArgumentCaptor.forClass(StockReceiptConfirmedIntegrationEvent.class);
        verify(publisher)
                .publish(
                        event.capture(),
                        eq(new AggregateReference(InventoryAggregateTypes.STOCK_RECEIPT, receiptId.toString())),
                        eq(new PublicationTarget(
                                InventoryEventDestinations.STOCK_RECEIPT_EVENTS, receiptId.toString())),
                        eq(reportedAt));
        assertThat(event.getValue().getReceiptId()).isEqualTo(receiptId);
        assertThat(event.getValue().getOwnerId()).isEqualTo(uuid(1));
        assertThat(event.getValue().getFacilityId()).isEqualTo(uuid(2));
        assertThat(event.getValue().getLocationId()).isEqualTo(uuid(3));
        assertThat(event.getValue().getSku()).isEqualTo("SKU-A");
        assertThat(event.getValue().getQuantity()).isEqualTo(10);
    }

    private static UUID uuid(long value) {
        return new UUID(0, value);
    }
}
