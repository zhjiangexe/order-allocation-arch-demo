package com.flowzati.archone.ordering.entrypoint.messaging;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.flowzati.archone.contracts.inventory.v1.OrderStockReservedIntegrationEvent;
import com.flowzati.archone.foundation.identity.IdGenerator;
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
        UUID orderId = IdGenerator.nextId();
        Instant reservedAt = Instant.parse("2026-08-10T02:00:00Z");

        consumer.onStockReserved(new OrderStockReservedIntegrationEvent(
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                orderId,
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                List.of(new OrderStockReservedIntegrationEvent.ReservedMove(
                        IdGenerator.nextId(), IdGenerator.nextId(), "SKU-1", 1)),
                reservedAt.plusSeconds(3600),
                50,
                reservedAt));

        verify(allocationUsecase).execute(new RecordOrderAllocationCommand(orderId, reservedAt));
    }
}
