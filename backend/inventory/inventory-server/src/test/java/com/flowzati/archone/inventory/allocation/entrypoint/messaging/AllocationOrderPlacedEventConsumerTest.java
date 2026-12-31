package com.flowzati.archone.inventory.allocation.entrypoint.messaging;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.flowzati.archone.contracts.ordering.v1.OrderPlacedIntegrationEvent;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inventory.allocation.application.invocation.AllocateOrderCommand;
import com.flowzati.archone.inventory.allocation.application.usecase.AllocateOrderUsecase;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AllocationOrderPlacedEventConsumerTest {

    @Test
    void shouldTranslateOrderPlacedEventToAllocationCommand() {
        AllocateOrderUsecase allocateOrderUsecase = mock(AllocateOrderUsecase.class);
        AllocationOrderPlacedEventConsumer consumer = new AllocationOrderPlacedEventConsumer(allocateOrderUsecase);
        UUID orderId = IdGenerator.nextId();

        consumer.onOrderPlaced(
                new OrderPlacedIntegrationEvent(IdGenerator.nextId(), orderId, Instant.parse("2026-08-10T02:00:00Z")));

        verify(allocateOrderUsecase).execute(new AllocateOrderCommand(orderId));
    }
}
