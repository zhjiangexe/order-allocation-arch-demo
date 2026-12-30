package com.flowzati.archone.ordering.entrypoint.messaging;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.flowzati.archone.contracts.inventory.v1.OrderStockReservedIntegrationEvent;
import com.flowzati.archone.ordering.application.invocation.RecordOrderAllocationCommand;
import com.flowzati.archone.ordering.application.usecase.RecordOrderAllocationUsecase;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderingAllocationResultEventConsumerTest {

    @Test
    void translatesStockReservationToOrderingCommand() {
        RecordOrderAllocationUsecase allocationUsecase = mock(RecordOrderAllocationUsecase.class);
        OrderingAllocationResultEventConsumer consumer = new OrderingAllocationResultEventConsumer(allocationUsecase);
        UUID orderId = UUID.randomUUID();
        Instant reservedAt = Instant.parse("2026-08-10T02:00:00Z");

        consumer.onStockReserved(new OrderStockReservedIntegrationEvent(
                UUID.randomUUID(),
                UUID.randomUUID(),
                orderId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                List.of(new OrderStockReservedIntegrationEvent.ReservedMove(
                        UUID.randomUUID(), UUID.randomUUID(), "SKU-1", 1)),
                reservedAt.plusSeconds(3600),
                50,
                reservedAt));

        verify(allocationUsecase).execute(new RecordOrderAllocationCommand(orderId, reservedAt));
    }
}
