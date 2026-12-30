package com.flowzati.archone.outbound.shipment.entrypoint.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.flowzati.archone.contracts.inventory.v1.OrderAllocationCommittedIntegrationEvent;
import com.flowzati.archone.outbound.shipment.application.invocation.CreateShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.usecase.CreateShipmentUsecase;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OutboundFulfillmentHandoffEventConsumerTest {

    @Test
    void mapsStockOperationAssignmentToShipmentCommand() {
        CreateShipmentUsecase usecase = mock(CreateShipmentUsecase.class);
        var consumer = new OutboundFulfillmentHandoffEventConsumer(usecase);
        UUID stockOperationId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID facilityId = UUID.randomUUID();
        UUID orderLineId = UUID.randomUUID();
        UUID moveId = UUID.randomUUID();
        UUID sourceLocationId = UUID.randomUUID();
        Instant assignedAt = Instant.parse("2026-08-11T01:00:00Z");
        Instant dispatchBy = Instant.parse("2026-08-11T08:00:00Z");
        var event = new OrderAllocationCommittedIntegrationEvent(
                UUID.randomUUID(),
                stockOperationId,
                orderId,
                ownerId,
                facilityId,
                UUID.randomUUID(),
                sourceLocationId,
                UUID.randomUUID(),
                List.of(new OrderAllocationCommittedIntegrationEvent.AssignedMove(
                        orderLineId,
                        moveId,
                        "SKU-1",
                        3,
                        List.of(new OrderAllocationCommittedIntegrationEvent.BatchPick(
                                UUID.randomUUID(), sourceLocationId, 3)))),
                dispatchBy,
                80,
                assignedAt);

        consumer.onStockOperationAssigned(event);

        ArgumentCaptor<CreateShipmentCommand> command = ArgumentCaptor.forClass(CreateShipmentCommand.class);
        verify(usecase).handle(command.capture());
        assertThat(command.getValue().shipmentId()).isNotNull();
        assertThat(command.getValue().stockOperationId()).isEqualTo(stockOperationId);
        assertThat(command.getValue().orderId()).isEqualTo(orderId);
        assertThat(command.getValue().ownerId()).isEqualTo(ownerId);
        assertThat(command.getValue().facilityId()).isEqualTo(facilityId);
        assertThat(command.getValue().lines()).singleElement().satisfies(line -> {
            assertThat(line.orderLineId()).isEqualTo(orderLineId);
            assertThat(line.moveId()).isEqualTo(moveId);
            assertThat(line.sourceLocationId()).isEqualTo(sourceLocationId);
            assertThat(line.quantity()).isEqualTo(3);
        });
        assertThat(command.getValue().dispatchBy()).isEqualTo(dispatchBy);
        assertThat(command.getValue().releasePriority()).isEqualTo(80);
        assertThat(command.getValue().createdAt()).isEqualTo(assignedAt);
    }
}
