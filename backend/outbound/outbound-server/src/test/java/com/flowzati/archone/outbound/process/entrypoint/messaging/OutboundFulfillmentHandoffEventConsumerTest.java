package com.flowzati.archone.outbound.process.entrypoint.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.flowzati.archone.contracts.inventory.v1.OrderAllocationCommittedIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservationLostIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservedIntegrationEvent;
import com.flowzati.archone.outbound.process.application.invocation.CreatePickingWorkCommand;
import com.flowzati.archone.outbound.process.application.usecase.CreatePickingWorkUsecase;
import com.flowzati.archone.outbound.shipment.application.invocation.CreateShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.HoldShipmentForStockCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.MovementLine;
import com.flowzati.archone.outbound.shipment.application.usecase.CreateShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.HoldShipmentForStockUsecase;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OutboundFulfillmentHandoffEventConsumerTest {

    private static final Instant NOW = Instant.parse("2026-08-11T01:00:00Z");
    private static final Instant DISPATCH_BY = Instant.parse("2026-08-11T08:00:00Z");

    private final UUID stockOperationId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();
    private final UUID ownerId = UUID.randomUUID();
    private final UUID facilityId = UUID.randomUUID();
    private final UUID orderLineId = UUID.randomUUID();
    private final UUID moveId = UUID.randomUUID();

    private final CreateShipmentUsecase createShipment = mock(CreateShipmentUsecase.class);
    private final CreatePickingWorkUsecase createPickingWork = mock(CreatePickingWorkUsecase.class);
    private final HoldShipmentForStockUsecase holdShipment = mock(HoldShipmentForStockUsecase.class);
    private final OutboundFulfillmentHandoffEventConsumer consumer =
            new OutboundFulfillmentHandoffEventConsumer(createShipment, createPickingWork, holdShipment);

    @Test
    void createsTheShipmentWhenStockIsReserved() {
        consumer.onStockReserved(new OrderStockReservedIntegrationEvent(
                UUID.randomUUID(),
                stockOperationId,
                orderId,
                ownerId,
                facilityId,
                List.of(new OrderStockReservedIntegrationEvent.ReservedMove(orderLineId, moveId, "SKU-1", 3)),
                DISPATCH_BY,
                80,
                NOW));

        ArgumentCaptor<CreateShipmentCommand> command = ArgumentCaptor.forClass(CreateShipmentCommand.class);
        verify(createShipment).handle(command.capture());
        assertThat(command.getValue().shipmentId()).isNotNull();
        assertThat(command.getValue())
                .isEqualTo(new CreateShipmentCommand(
                        command.getValue().shipmentId(),
                        stockOperationId,
                        orderId,
                        ownerId,
                        facilityId,
                        List.of(new MovementLine(orderLineId, moveId, "SKU-1", 3)),
                        DISPATCH_BY,
                        80,
                        NOW));
    }

    @Test
    void createsOnePickPerLocationAndExpiryDateWhenLocationsAreAssigned() {
        UUID locationA = UUID.randomUUID();
        UUID locationB = UUID.randomUUID();
        UUID waveId = UUID.randomUUID();
        consumer.onStockOperationAssigned(new OrderAllocationCommittedIntegrationEvent(
                UUID.randomUUID(),
                stockOperationId,
                orderId,
                ownerId,
                facilityId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                List.of(new OrderAllocationCommittedIntegrationEvent.AssignedMove(
                        orderLineId,
                        moveId,
                        "SKU-1",
                        6,
                        List.of(
                                new OrderAllocationCommittedIntegrationEvent.BatchPick(UUID.randomUUID(), locationA, 1),
                                new OrderAllocationCommittedIntegrationEvent.BatchPick(UUID.randomUUID(), locationA, 3),
                                new OrderAllocationCommittedIntegrationEvent.BatchPick(
                                        UUID.randomUUID(), locationB, 1, LocalDate.of(2027, 3, 1), true),
                                new OrderAllocationCommittedIntegrationEvent.BatchPick(
                                        UUID.randomUUID(), locationB, 1, LocalDate.of(2027, 6, 1), true)))),
                DISPATCH_BY,
                80,
                NOW,
                waveId));

        ArgumentCaptor<CreatePickingWorkCommand> command = ArgumentCaptor.forClass(CreatePickingWorkCommand.class);
        verify(createPickingWork).execute(command.capture());
        assertThat(command.getValue().stockOperationId()).isEqualTo(stockOperationId);
        assertThat(command.getValue().waveId())
                .as("Inventory 帶回的放行識別碼，用來認出已收回那一次放行的結果")
                .isEqualTo(waveId);
        assertThat(command.getValue().picks())
                .containsExactlyInAnyOrder(
                        new CreatePickingWorkCommand.Pick(orderLineId, moveId, "SKU-1", locationA, 4),
                        new CreatePickingWorkCommand.Pick(
                                orderLineId, moveId, "SKU-1", locationB, 1, LocalDate.of(2027, 3, 1), true),
                        new CreatePickingWorkCommand.Pick(
                                orderLineId, moveId, "SKU-1", locationB, 1, LocalDate.of(2027, 6, 1), true));
    }

    @Test
    void holdsTheShipmentWhenTheReservationIsLost() {
        consumer.onStockReservationLost(
                new OrderStockReservationLostIntegrationEvent(UUID.randomUUID(), stockOperationId, orderId, NOW));

        verify(holdShipment).execute(new HoldShipmentForStockCommand(stockOperationId));
    }
}
