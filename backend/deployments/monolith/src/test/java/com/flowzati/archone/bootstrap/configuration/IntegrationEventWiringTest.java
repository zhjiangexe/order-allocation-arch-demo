package com.flowzati.archone.bootstrap.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.flowzati.archone.contracts.fulfillment.v1.FulfillmentEventDestinations;
import com.flowzati.archone.contracts.fulfillment.v1.OrderingCancellationRequestedIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.InventoryEventDestinations;
import com.flowzati.archone.contracts.inventory.v1.OrderAllocationCommittedIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservationLostIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservedIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OutboundMovementsCompletedIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.StockAvailabilityIncreasedIntegrationEvent;
import com.flowzati.archone.contracts.ordering.v1.OrderCancelledIntegrationEvent;
import com.flowzati.archone.contracts.ordering.v1.OrderPlacedIntegrationEvent;
import com.flowzati.archone.contracts.ordering.v1.OrderingEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.OutboundEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.PutbackConfirmedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentCancelledIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentHandedOverIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentReleasedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentUnreleasedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.UnreturnedGoodsReportedIntegrationEvent;
import com.flowzati.archone.inventory.allocation.application.usecase.AllocateOrderUsecase;
import com.flowzati.archone.inventory.allocation.application.usecase.AssignStockLocationsUsecase;
import com.flowzati.archone.inventory.allocation.application.usecase.ReserveNextStockOperationUsecase;
import com.flowzati.archone.inventory.allocation.application.usecase.UnassignStockLocationsUsecase;
import com.flowzati.archone.inventory.allocation.entrypoint.messaging.AllocationEventSubscriptions;
import com.flowzati.archone.inventory.allocation.entrypoint.messaging.AllocationInventoryAvailabilityEventConsumer;
import com.flowzati.archone.inventory.allocation.entrypoint.messaging.AllocationOrderPlacedEventConsumer;
import com.flowzati.archone.inventory.allocation.entrypoint.messaging.AllocationShipmentReleaseEventConsumer;
import com.flowzati.archone.inventory.movement.application.usecase.CancelSourceStockMovementsUsecase;
import com.flowzati.archone.inventory.movement.application.usecase.CancelStockOperationUsecase;
import com.flowzati.archone.inventory.movement.application.usecase.CompleteOutboundMovementsUsecase;
import com.flowzati.archone.inventory.movement.application.usecase.PutBackStockUsecase;
import com.flowzati.archone.inventory.movement.application.usecase.RecountUnreturnedStockUsecase;
import com.flowzati.archone.inventory.movement.entrypoint.messaging.AllocationOrderCancellationEventConsumer;
import com.flowzati.archone.inventory.movement.entrypoint.messaging.MovementEventSubscriptions;
import com.flowzati.archone.inventory.movement.entrypoint.messaging.ShipmentCancellationEventConsumer;
import com.flowzati.archone.inventory.movement.entrypoint.messaging.ShipmentHandoverEventConsumer;
import com.flowzati.archone.messaging.events.EventMessageHeaders;
import com.flowzati.archone.messaging.events.IntegrationEventDeserializer;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcher;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventHandlers;
import com.flowzati.archone.messaging.events.IntegrationEventNameMapping;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.ordering.application.usecase.CancelOrderUsecase;
import com.flowzati.archone.ordering.application.usecase.CompleteOrderCancellationRequestUsecase;
import com.flowzati.archone.ordering.application.usecase.RecordOrderAllocationUsecase;
import com.flowzati.archone.ordering.application.usecase.RecordOrderFulfillmentUsecase;
import com.flowzati.archone.ordering.entrypoint.messaging.OrderingAllocationResultEventConsumer;
import com.flowzati.archone.ordering.entrypoint.messaging.OrderingCancellationRequestEventConsumer;
import com.flowzati.archone.ordering.entrypoint.messaging.OrderingEventSubscriptions;
import com.flowzati.archone.ordering.entrypoint.messaging.OrderingFulfillmentCompletionEventConsumer;
import com.flowzati.archone.outbound.process.application.usecase.CreatePickingWorkUsecase;
import com.flowzati.archone.outbound.process.entrypoint.messaging.OutboundFulfillmentHandoffEventConsumer;
import com.flowzati.archone.outbound.shipment.application.usecase.CreateShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.HoldShipmentForStockUsecase;
import com.flowzati.archone.outbound.shipment.entrypoint.messaging.OutboundEventSubscriptions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class IntegrationEventWiringTest {

    @Test
    void declaresStableMappingsAndTenExplicitTramShapedSubscriptions() {
        IntegrationEventDispatcherFactory factory = factory();

        contextRunner(factory).run(context -> {
            assertThat(context).hasSingleBean(IntegrationEventNameMapping.class);
            assertThat(context).doesNotHaveBean(IntegrationEventHandlers.class);
            assertThat(context.getBeansOfType(IntegrationEventDispatcher.class)).hasSize(10);

            IntegrationEventNameMapping mapping = context.getBean(IntegrationEventNameMapping.class);
            IntegrationEventDeserializer deserializer = mock(IntegrationEventDeserializer.class);
            verifySubscriptionCalls(factory, deserializer, mapping);
        });
    }

    @Test
    void keepsSubscriptionsDeclaredWhenContainerAutoStartupIsDisabled() {
        contextRunner(factory())
                .withPropertyValues("spring.kafka.listener.auto-startup=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(IntegrationEventHandlers.class);
                    assertThat(context.getBeansOfType(IntegrationEventDispatcher.class))
                            .hasSize(10);
                });
    }

    @Test
    void temporalModeDisablesEveryEventChoreographyDriver() {
        contextRunner(factory())
                .withPropertyValues("archone.fulfillment.orchestration-mode=temporal")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(OutboundFulfillmentHandoffEventConsumer.class);
                    assertThat(context).doesNotHaveBean(ShipmentHandoverEventConsumer.class);
                    assertThat(context).doesNotHaveBean(OrderingFulfillmentCompletionEventConsumer.class);
                    assertThat(context).doesNotHaveBean(OrderingCancellationRequestEventConsumer.class);
                    assertThat(context).doesNotHaveBean(AllocationOrderPlacedEventConsumer.class);
                    assertThat(context).doesNotHaveBean(AllocationShipmentReleaseEventConsumer.class);
                    // Allocation projection、Order cancellation、出貨單取消與放回，以及 availability reconciliation 仍是一般事件 consumer。
                    assertThat(context.getBeansOfType(IntegrationEventDispatcher.class))
                            .hasSize(4);
                });
    }

    @Test
    void doesNotRequireADispatcherFactoryWhenConsumptionCapabilityIsDisabled() {
        disabledContext("archone.messaging.core.enabled=false");
        disabledContext("archone.messaging.consumer.kafka.enabled=false");
        disabledContext("archone.messaging.events.dispatcher.enabled=false");
    }

    private void disabledContext(String property) {
        contextRunner(null).withPropertyValues(property).run(context -> {
            assertThat(context).hasSingleBean(IntegrationEventNameMapping.class);
            assertThat(context).doesNotHaveBean(IntegrationEventHandlers.class);
            assertThat(context).doesNotHaveBean(IntegrationEventDispatcher.class);
        });
    }

    private ApplicationContextRunner contextRunner(IntegrationEventDispatcherFactory factory) {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(
                        IntegrationEventContractConfiguration.class,
                        KafkaConsumerConfiguration.class,
                        OrderingAllocationResultEventConsumer.class,
                        AllocationOrderPlacedEventConsumer.class,
                        AllocationOrderCancellationEventConsumer.class,
                        AllocationShipmentReleaseEventConsumer.class,
                        ShipmentCancellationEventConsumer.class,
                        AllocationInventoryAvailabilityEventConsumer.class,
                        OutboundFulfillmentHandoffEventConsumer.class,
                        ShipmentHandoverEventConsumer.class,
                        OrderingFulfillmentCompletionEventConsumer.class,
                        OrderingCancellationRequestEventConsumer.class)
                .withBean(RecordOrderAllocationUsecase.class, () -> mock(RecordOrderAllocationUsecase.class))
                .withBean(AllocateOrderUsecase.class, () -> mock(AllocateOrderUsecase.class))
                .withBean(CancelSourceStockMovementsUsecase.class, () -> mock(CancelSourceStockMovementsUsecase.class))
                .withBean(CancelStockOperationUsecase.class, () -> mock(CancelStockOperationUsecase.class))
                .withBean(PutBackStockUsecase.class, () -> mock(PutBackStockUsecase.class))
                .withBean(RecountUnreturnedStockUsecase.class, () -> mock(RecountUnreturnedStockUsecase.class))
                .withBean(ReserveNextStockOperationUsecase.class, () -> mock(ReserveNextStockOperationUsecase.class))
                .withBean(AssignStockLocationsUsecase.class, () -> mock(AssignStockLocationsUsecase.class))
                .withBean(UnassignStockLocationsUsecase.class, () -> mock(UnassignStockLocationsUsecase.class))
                .withBean(CreatePickingWorkUsecase.class, () -> mock(CreatePickingWorkUsecase.class))
                .withBean(HoldShipmentForStockUsecase.class, () -> mock(HoldShipmentForStockUsecase.class))
                .withBean(CreateShipmentUsecase.class, () -> mock(CreateShipmentUsecase.class))
                .withBean(CompleteOutboundMovementsUsecase.class, () -> mock(CompleteOutboundMovementsUsecase.class))
                .withBean(IntegrationEventPublisher.class, () -> mock(IntegrationEventPublisher.class))
                .withBean(RecordOrderFulfillmentUsecase.class, () -> mock(RecordOrderFulfillmentUsecase.class));
        runner = runner.withBean(
                CompleteOrderCancellationRequestUsecase.class,
                () -> mock(CompleteOrderCancellationRequestUsecase.class));
        runner = runner.withBean(CancelOrderUsecase.class, () -> mock(CancelOrderUsecase.class));
        return factory == null ? runner : runner.withBean(IntegrationEventDispatcherFactory.class, () -> factory);
    }

    private IntegrationEventDispatcherFactory factory() {
        IntegrationEventDispatcherFactory factory = mock(IntegrationEventDispatcherFactory.class);
        IntegrationEventDispatcher dispatcher = mock(IntegrationEventDispatcher.class);
        when(factory.make(anyString(), any(IntegrationEventHandlers.class))).thenReturn(dispatcher);
        return factory;
    }

    private void verifySubscriptionCalls(
            IntegrationEventDispatcherFactory factory,
            IntegrationEventDeserializer deserializer,
            IntegrationEventNameMapping mapping) {
        ArgumentCaptor<IntegrationEventHandlers> orderingHandlers =
                ArgumentCaptor.forClass(IntegrationEventHandlers.class);
        verify(factory).make(eq(OrderingEventSubscriptions.ALLOCATION_RESULTS), orderingHandlers.capture());
        assertThat(orderingHandlers.getValue().destinations())
                .containsExactly(InventoryEventDestinations.ALLOCATION_EVENTS);
        assertThat(new IntegrationEventDispatcher(deserializer, orderingHandlers.getValue(), mapping, event -> {}))
                .matches(dispatcher -> dispatcher.supports(
                        InventoryEventDestinations.ALLOCATION_EVENTS,
                        OrderStockReservedIntegrationEvent.EVENT_TYPE,
                        EventMessageHeaders.INITIAL_CONTRACT_VERSION));

        ArgumentCaptor<IntegrationEventHandlers> orderLifecycleHandlers =
                ArgumentCaptor.forClass(IntegrationEventHandlers.class);
        verify(factory).make(eq(AllocationEventSubscriptions.ORDER_PLACEMENT), orderLifecycleHandlers.capture());
        assertThat(orderLifecycleHandlers.getValue().destinations())
                .containsExactly(OrderingEventDestinations.ORDER_EVENTS);
        assertThat(new IntegrationEventDispatcher(
                        deserializer, orderLifecycleHandlers.getValue(), mapping, event -> {}))
                .matches(dispatcher -> dispatcher.supports(
                        OrderingEventDestinations.ORDER_EVENTS,
                        OrderPlacedIntegrationEvent.EVENT_TYPE,
                        EventMessageHeaders.INITIAL_CONTRACT_VERSION));

        ArgumentCaptor<IntegrationEventHandlers> cancellationHandlers =
                ArgumentCaptor.forClass(IntegrationEventHandlers.class);
        verify(factory).make(eq(MovementEventSubscriptions.ORDER_CANCELLATIONS), cancellationHandlers.capture());
        assertThat(new IntegrationEventDispatcher(deserializer, cancellationHandlers.getValue(), mapping, event -> {}))
                .matches(dispatcher -> dispatcher.supports(
                        OrderingEventDestinations.ORDER_EVENTS,
                        OrderCancelledIntegrationEvent.EVENT_TYPE,
                        EventMessageHeaders.INITIAL_CONTRACT_VERSION));

        ArgumentCaptor<IntegrationEventHandlers> stoppedShipmentHandlers =
                ArgumentCaptor.forClass(IntegrationEventHandlers.class);
        verify(factory).make(eq(MovementEventSubscriptions.SHIPMENT_CANCELLATIONS), stoppedShipmentHandlers.capture());
        for (String eventType : java.util.List.of(
                ShipmentCancelledIntegrationEvent.EVENT_TYPE,
                PutbackConfirmedIntegrationEvent.EVENT_TYPE,
                UnreturnedGoodsReportedIntegrationEvent.EVENT_TYPE)) {
            assertThat(new IntegrationEventDispatcher(
                            deserializer, stoppedShipmentHandlers.getValue(), mapping, event -> {}))
                    .matches(dispatcher -> dispatcher.supports(
                            OutboundEventDestinations.SHIPMENT_EVENTS,
                            eventType,
                            EventMessageHeaders.INITIAL_CONTRACT_VERSION));
        }

        ArgumentCaptor<IntegrationEventHandlers> inventoryHandlers =
                ArgumentCaptor.forClass(IntegrationEventHandlers.class);
        verify(factory).make(eq(AllocationEventSubscriptions.INVENTORY_AVAILABILITY), inventoryHandlers.capture());
        assertThat(inventoryHandlers.getValue().destinations())
                .containsExactly(InventoryEventDestinations.STOCK_EVENTS);
        assertThat(new IntegrationEventDispatcher(deserializer, inventoryHandlers.getValue(), mapping, event -> {}))
                .matches(dispatcher -> dispatcher.supports(
                        InventoryEventDestinations.STOCK_EVENTS,
                        StockAvailabilityIncreasedIntegrationEvent.EVENT_TYPE,
                        EventMessageHeaders.INITIAL_CONTRACT_VERSION));

        ArgumentCaptor<IntegrationEventHandlers> fulfillmentHandlers =
                ArgumentCaptor.forClass(IntegrationEventHandlers.class);
        verify(factory).make(eq(OutboundEventSubscriptions.FULFILLMENT_HANDOFF), fulfillmentHandlers.capture());
        assertThat(fulfillmentHandlers.getValue().destinations())
                .containsExactly(InventoryEventDestinations.ALLOCATION_EVENTS);
        assertThat(new IntegrationEventDispatcher(deserializer, fulfillmentHandlers.getValue(), mapping, event -> {}))
                .matches(dispatcher -> dispatcher.supports(
                        InventoryEventDestinations.ALLOCATION_EVENTS,
                        OrderAllocationCommittedIntegrationEvent.EVENT_TYPE,
                        EventMessageHeaders.INITIAL_CONTRACT_VERSION));

        for (String eventType : java.util.List.of(
                OrderStockReservedIntegrationEvent.EVENT_TYPE, OrderStockReservationLostIntegrationEvent.EVENT_TYPE)) {
            assertThat(new IntegrationEventDispatcher(
                            deserializer, fulfillmentHandlers.getValue(), mapping, event -> {}))
                    .matches(dispatcher -> dispatcher.supports(
                            InventoryEventDestinations.ALLOCATION_EVENTS,
                            eventType,
                            EventMessageHeaders.INITIAL_CONTRACT_VERSION));
        }

        ArgumentCaptor<IntegrationEventHandlers> releaseHandlers =
                ArgumentCaptor.forClass(IntegrationEventHandlers.class);
        verify(factory).make(eq(AllocationEventSubscriptions.SHIPMENT_RELEASES), releaseHandlers.capture());
        assertThat(new IntegrationEventDispatcher(deserializer, releaseHandlers.getValue(), mapping, event -> {}))
                .matches(dispatcher -> dispatcher.supports(
                        OutboundEventDestinations.SHIPMENT_EVENTS,
                        ShipmentReleasedIntegrationEvent.EVENT_TYPE,
                        EventMessageHeaders.INITIAL_CONTRACT_VERSION))
                .as("放行與收回用同一個訂閱，才會依發生順序處理")
                .matches(dispatcher -> dispatcher.supports(
                        OutboundEventDestinations.SHIPMENT_EVENTS,
                        ShipmentUnreleasedIntegrationEvent.EVENT_TYPE,
                        EventMessageHeaders.INITIAL_CONTRACT_VERSION));

        ArgumentCaptor<IntegrationEventHandlers> handoverHandlers =
                ArgumentCaptor.forClass(IntegrationEventHandlers.class);
        verify(factory).make(eq(MovementEventSubscriptions.SHIPMENT_HANDOVER), handoverHandlers.capture());
        assertThat(new IntegrationEventDispatcher(deserializer, handoverHandlers.getValue(), mapping, event -> {}))
                .matches(dispatcher -> dispatcher.supports(
                        OutboundEventDestinations.HANDOVER_EVENTS,
                        ShipmentHandedOverIntegrationEvent.EVENT_TYPE,
                        EventMessageHeaders.INITIAL_CONTRACT_VERSION));

        ArgumentCaptor<IntegrationEventHandlers> completionHandlers =
                ArgumentCaptor.forClass(IntegrationEventHandlers.class);
        verify(factory).make(eq(OrderingEventSubscriptions.FULFILLMENT_COMPLETION), completionHandlers.capture());
        assertThat(new IntegrationEventDispatcher(deserializer, completionHandlers.getValue(), mapping, event -> {}))
                .matches(dispatcher -> dispatcher.supports(
                        InventoryEventDestinations.OUTBOUND_MOVEMENT_EVENTS,
                        OutboundMovementsCompletedIntegrationEvent.EVENT_TYPE,
                        EventMessageHeaders.INITIAL_CONTRACT_VERSION));
        ArgumentCaptor<IntegrationEventHandlers> shipmentCancellationHandlers =
                ArgumentCaptor.forClass(IntegrationEventHandlers.class);
        verify(factory)
                .make(eq(OrderingEventSubscriptions.CANCELLATION_REQUESTS), shipmentCancellationHandlers.capture());
        assertThat(new IntegrationEventDispatcher(
                        deserializer, shipmentCancellationHandlers.getValue(), mapping, event -> {}))
                .matches(dispatcher -> dispatcher.supports(
                        FulfillmentEventDestinations.ORDERING_CANCELLATION_REQUESTS,
                        OrderingCancellationRequestedIntegrationEvent.EVENT_TYPE,
                        EventMessageHeaders.INITIAL_CONTRACT_VERSION));
    }
}
