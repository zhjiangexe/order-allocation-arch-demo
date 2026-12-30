package com.flowzati.archone.inventory.reservation.assignment.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.flowzati.archone.contracts.inventory.v1.InventoryEventDestinations;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservationLostIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservedIntegrationEvent;
import com.flowzati.archone.inventory.allocation.application.event.StockReservationLost;
import com.flowzati.archone.inventory.allocation.application.event.StockReserved;
import com.flowzati.archone.inventory.allocation.infrastructure.messaging.StockReservationLostIntegrationEventAdapter;
import com.flowzati.archone.inventory.allocation.infrastructure.messaging.StockReservedIntegrationEventAdapter;
import com.flowzati.archone.inventory.movement.domain.enums.MovementSourceType;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationSource;
import com.flowzati.archone.messaging.events.IntegrationEventPublication;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class StockReservationIntegrationEventAdaptersTest {

    private static final Instant NOW = Instant.parse("2026-08-27T02:00:00Z");
    private static final UUID OPERATION_ID = new UUID(0, 1);
    private static final UUID ORDER_ID = new UUID(0, 2);
    private static final StockOperationSource ORDER = StockOperationSource.primaryOrder(ORDER_ID.toString());
    private static final StockOperationSource TRANSFER =
            new StockOperationSource(MovementSourceType.TRANSFER, "transfer-1", "PRIMARY");

    private final IntegrationEventPublisher publisher = mock(IntegrationEventPublisher.class);

    @Test
    void publishesTheReservedOrderKeyedByOrder() {
        new StockReservedIntegrationEventAdapter(publisher).publish(reserved(ORDER));

        IntegrationEventPublication publication = publication();
        assertThat(publication.target().destination()).isEqualTo(InventoryEventDestinations.ALLOCATION_EVENTS);
        assertThat(publication.target().partitionKey()).isEqualTo(ORDER_ID.toString());
        assertThat(publication.occurredAt()).isEqualTo(NOW);
        assertThat(publication.event()).isInstanceOfSatisfying(OrderStockReservedIntegrationEvent.class, event -> {
            assertThat(event.getStockOperationId()).isEqualTo(OPERATION_ID);
            assertThat(event.getOrderId()).isEqualTo(ORDER_ID);
            assertThat(event.getReservedAt()).isEqualTo(NOW);
            assertThat(event.getMoves())
                    .containsExactly(new OrderStockReservedIntegrationEvent.ReservedMove(
                            new UUID(0, 10), new UUID(0, 11), "SKU-1", 5));
        });
    }

    @Test
    void publishesTheLostReservationOnTheSameTopicAndKey() {
        new StockReservationLostIntegrationEventAdapter(publisher)
                .publish(new StockReservationLost(OPERATION_ID, ORDER, NOW));

        IntegrationEventPublication publication = publication();
        assertThat(publication.target().destination()).isEqualTo(InventoryEventDestinations.ALLOCATION_EVENTS);
        assertThat(publication.target().partitionKey()).isEqualTo(ORDER_ID.toString());
        assertThat(publication.event())
                .isInstanceOfSatisfying(OrderStockReservationLostIntegrationEvent.class, event -> {
                    assertThat(event.getStockOperationId()).isEqualTo(OPERATION_ID);
                    assertThat(event.getOrderId()).isEqualTo(ORDER_ID);
                    assertThat(event.getLostAt()).isEqualTo(NOW);
                });
    }

    @Test
    void keepsNonOrderSourcesInsideInventory() {
        new StockReservedIntegrationEventAdapter(publisher).publish(reserved(TRANSFER));
        new StockReservationLostIntegrationEventAdapter(publisher)
                .publish(new StockReservationLost(OPERATION_ID, TRANSFER, NOW));

        verify(publisher, never()).publish(any(IntegrationEventPublication.class));
    }

    private IntegrationEventPublication publication() {
        ArgumentCaptor<IntegrationEventPublication> captor = ArgumentCaptor.forClass(IntegrationEventPublication.class);
        verify(publisher).publish(captor.capture());
        return captor.getValue();
    }

    private static StockReserved reserved(StockOperationSource source) {
        return new StockReserved(
                OPERATION_ID,
                new UUID(0, 3),
                source,
                new UUID(0, 4),
                NOW.plusSeconds(3600),
                50,
                NOW,
                List.of(new StockReserved.Move(new UUID(0, 11), new UUID(0, 10).toString(), "SKU-1", 5)));
    }
}
