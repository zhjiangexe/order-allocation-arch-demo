package com.flowzati.archone.fulfillment.entrypoint.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.flowzati.archone.contracts.inventory.v1.OrderStockReservationLostIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservedIntegrationEvent;
import com.flowzati.archone.contracts.ordering.v1.OrderPlacedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentCancelledIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentHandedOverIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentReleasedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentUnreleasedIntegrationEvent;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.fulfillment.application.invocation.RecordShipmentCancelledCommand;
import com.flowzati.archone.fulfillment.application.invocation.RecordShipmentHandedOverCommand;
import com.flowzati.archone.fulfillment.application.invocation.RecordShipmentReleasedCommand;
import com.flowzati.archone.fulfillment.application.invocation.RecordShipmentUnreleasedCommand;
import com.flowzati.archone.fulfillment.application.invocation.RecordStockReservationLostCommand;
import com.flowzati.archone.fulfillment.application.invocation.RecordStockReservedCommand;
import com.flowzati.archone.fulfillment.application.invocation.ReservedStockMoveLine;
import com.flowzati.archone.fulfillment.application.invocation.StartOrderFulfillmentCommand;
import com.flowzati.archone.fulfillment.application.usecase.HandleOutboundCancellationOutcomeUsecase;
import com.flowzati.archone.fulfillment.application.usecase.RecordOrderingCancellationOutcomeUsecase;
import com.flowzati.archone.fulfillment.application.usecase.RecordShipmentCancelledUsecase;
import com.flowzati.archone.fulfillment.application.usecase.RecordShipmentHandedOverUsecase;
import com.flowzati.archone.fulfillment.application.usecase.RecordShipmentReleasedUsecase;
import com.flowzati.archone.fulfillment.application.usecase.RecordShipmentUnreleasedUsecase;
import com.flowzati.archone.fulfillment.application.usecase.RecordStockReservationLostUsecase;
import com.flowzati.archone.fulfillment.application.usecase.RecordStockReservedUsecase;
import com.flowzati.archone.fulfillment.application.usecase.StartOrderFulfillmentUsecase;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcher;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventHandlers;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class FulfillmentEventConsumersTest {

    private static final UUID ORDER_ID = IdGenerator.nextId();
    private static final Instant AT = Instant.parse("2026-08-19T10:00:00Z");

    private final IntegrationEventDispatcherFactory factory = mock(IntegrationEventDispatcherFactory.class);

    private ApplicationContextRunner runner(String mode) {
        when(factory.make(anyString(), any(IntegrationEventHandlers.class)))
                .thenReturn(mock(IntegrationEventDispatcher.class));
        return new ApplicationContextRunner()
                .withUserConfiguration(
                        TemporalOrderPlacedEventConsumer.class,
                        TemporalStockReservedEventConsumer.class,
                        TemporalShipmentReleaseEventConsumer.class,
                        TemporalShipmentHandedOverEventConsumer.class,
                        TemporalShipmentCancelledEventConsumer.class,
                        EventDrivenOutboundCancellationOutcomeEventConsumer.class,
                        EventDrivenOrderingCancellationOutcomeEventConsumer.class)
                .withPropertyValues("archone.fulfillment.orchestration-mode=" + mode)
                .withBean(IntegrationEventDispatcherFactory.class, () -> factory)
                .withBean(StartOrderFulfillmentUsecase.class, () -> mock(StartOrderFulfillmentUsecase.class))
                .withBean(RecordStockReservedUsecase.class, () -> mock(RecordStockReservedUsecase.class))
                .withBean(RecordStockReservationLostUsecase.class, () -> mock(RecordStockReservationLostUsecase.class))
                .withBean(RecordShipmentUnreleasedUsecase.class, () -> mock(RecordShipmentUnreleasedUsecase.class))
                .withBean(RecordShipmentReleasedUsecase.class, () -> mock(RecordShipmentReleasedUsecase.class))
                .withBean(RecordShipmentHandedOverUsecase.class, () -> mock(RecordShipmentHandedOverUsecase.class))
                .withBean(RecordShipmentCancelledUsecase.class, () -> mock(RecordShipmentCancelledUsecase.class))
                .withBean(
                        HandleOutboundCancellationOutcomeUsecase.class,
                        () -> mock(HandleOutboundCancellationOutcomeUsecase.class))
                .withBean(
                        RecordOrderingCancellationOutcomeUsecase.class,
                        () -> mock(RecordOrderingCancellationOutcomeUsecase.class));
    }

    @Test
    void temporalModeOwnsTheWorkflowStartAndFactSignalSubscriptions() {
        runner("temporal").run(context -> {
            assertThat(context.getBeansOfType(IntegrationEventDispatcher.class)).hasSize(5);
            assertThat(context).doesNotHaveBean(EventDrivenOutboundCancellationOutcomeEventConsumer.class);
            verify(factory).make(eq("allocation-ordering-events"), any());
            verify(factory).make(eq("wms-fulfillment-handoff"), any());
            verify(factory).make(eq("inventory-shipment-releases"), any());
            verify(factory).make(eq("inventory-shipment-handover"), any());
            verify(factory).make(eq("temporal-shipment-cancellation"), any());
        });
    }

    @Test
    void eventModeOwnsOnlyTheCancellationResultSubscriptions() {
        runner("events").run(context -> {
            assertThat(context.getBeansOfType(IntegrationEventDispatcher.class)).hasSize(2);
            assertThat(context).doesNotHaveBean(TemporalOrderPlacedEventConsumer.class);
            verify(factory).make(eq("fulfillment-cancellation-wms-results"), any());
            verify(factory).make(eq("fulfillment-cancellation-ordering-results"), any());
        });
    }

    @Test
    void orderPlacedStartsTheFulfillmentWorkflow() {
        StartOrderFulfillmentUsecase usecase = mock(StartOrderFulfillmentUsecase.class);

        new TemporalOrderPlacedEventConsumer(usecase)
                .onOrderPlaced(new OrderPlacedIntegrationEvent(IdGenerator.nextId(), ORDER_ID, AT));

        verify(usecase).execute(new StartOrderFulfillmentCommand(ORDER_ID, AT));
    }

    @Test
    void lostReservationIsRecorded() {
        RecordStockReservationLostUsecase usecase = mock(RecordStockReservationLostUsecase.class);
        UUID stockOperationId = IdGenerator.nextId();

        new TemporalStockReservedEventConsumer(mock(RecordStockReservedUsecase.class), usecase)
                .onStockReservationLost(new OrderStockReservationLostIntegrationEvent(
                        IdGenerator.nextId(), stockOperationId, ORDER_ID, AT));

        verify(usecase).execute(new RecordStockReservationLostCommand(stockOperationId, ORDER_ID, AT));
    }

    @Test
    void stockReservationIsRecorded() {
        RecordStockReservedUsecase usecase = mock(RecordStockReservedUsecase.class);
        UUID stockOperationId = IdGenerator.nextId();
        UUID ownerId = IdGenerator.nextId();
        UUID facilityId = IdGenerator.nextId();
        UUID orderLineId = IdGenerator.nextId();
        UUID moveId = IdGenerator.nextId();

        new TemporalStockReservedEventConsumer(usecase, mock(RecordStockReservationLostUsecase.class))
                .onStockReserved(new OrderStockReservedIntegrationEvent(
                        IdGenerator.nextId(),
                        stockOperationId,
                        ORDER_ID,
                        ownerId,
                        facilityId,
                        List.of(new OrderStockReservedIntegrationEvent.ReservedMove(orderLineId, moveId, "SKU-1", 3)),
                        AT.plusSeconds(3600),
                        80,
                        AT));

        verify(usecase)
                .execute(new RecordStockReservedCommand(
                        stockOperationId,
                        ORDER_ID,
                        ownerId,
                        facilityId,
                        List.of(new ReservedStockMoveLine(orderLineId, moveId, "SKU-1", 3)),
                        AT.plusSeconds(3600),
                        80,
                        AT));
    }

    @Test
    void shipmentReleaseIsRecorded() {
        RecordShipmentReleasedUsecase usecase = mock(RecordShipmentReleasedUsecase.class);
        UUID shipmentId = IdGenerator.nextId();
        UUID waveId = IdGenerator.nextId();

        new TemporalShipmentReleaseEventConsumer(usecase, mock(RecordShipmentUnreleasedUsecase.class))
                .onShipmentReleased(new ShipmentReleasedIntegrationEvent(
                        IdGenerator.nextId(), shipmentId, IdGenerator.nextId(), ORDER_ID, waveId, AT));

        verify(usecase).execute(new RecordShipmentReleasedCommand(ORDER_ID, shipmentId, waveId, AT));
    }

    @Test
    void shipmentUnreleaseIsRecorded() {
        RecordShipmentUnreleasedUsecase usecase = mock(RecordShipmentUnreleasedUsecase.class);
        UUID shipmentId = IdGenerator.nextId();
        UUID waveId = IdGenerator.nextId();

        new TemporalShipmentReleaseEventConsumer(mock(RecordShipmentReleasedUsecase.class), usecase)
                .onShipmentUnreleased(new ShipmentUnreleasedIntegrationEvent(
                        IdGenerator.nextId(), shipmentId, IdGenerator.nextId(), ORDER_ID, waveId, AT));

        verify(usecase).execute(new RecordShipmentUnreleasedCommand(ORDER_ID, shipmentId, waveId, AT));
    }

    @Test
    void shipmentHandoverIsRecorded() {
        RecordShipmentHandedOverUsecase usecase = mock(RecordShipmentHandedOverUsecase.class);
        UUID shipmentId = IdGenerator.nextId();

        new TemporalShipmentHandedOverEventConsumer(usecase)
                .onShipmentHandedOver(new ShipmentHandedOverIntegrationEvent(
                        IdGenerator.nextId(),
                        shipmentId,
                        IdGenerator.nextId(),
                        ORDER_ID,
                        List.of(IdGenerator.nextId()),
                        AT));

        verify(usecase).execute(new RecordShipmentHandedOverCommand(ORDER_ID, shipmentId, AT));
    }

    @Test
    void shipmentCancellationIsRecordedWithItsRequest() {
        RecordShipmentCancelledUsecase usecase = mock(RecordShipmentCancelledUsecase.class);
        UUID shipmentId = IdGenerator.nextId();
        UUID cancellationRequestId = IdGenerator.nextId();

        new TemporalShipmentCancelledEventConsumer(usecase)
                .onShipmentCancelled(new ShipmentCancelledIntegrationEvent(
                        IdGenerator.nextId(),
                        shipmentId,
                        IdGenerator.nextId(),
                        ORDER_ID,
                        cancellationRequestId,
                        AT,
                        "customer request",
                        AT.plusSeconds(30),
                        List.of()));

        verify(usecase)
                .execute(new RecordShipmentCancelledCommand(
                        ORDER_ID, shipmentId, cancellationRequestId, AT.plusSeconds(30)));
    }
}
