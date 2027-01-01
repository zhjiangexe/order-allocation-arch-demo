package com.flowzati.archone.fulfillment.entrypoint.messaging;

import com.flowzati.archone.contracts.inventory.v1.InventoryEventDestinations;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservationLostIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservedIntegrationEvent;
import com.flowzati.archone.fulfillment.application.invocation.RecordStockReservationLostCommand;
import com.flowzati.archone.fulfillment.application.invocation.RecordStockReservedCommand;
import com.flowzati.archone.fulfillment.application.invocation.ReservedStockMoveLine;
import com.flowzati.archone.fulfillment.application.usecase.RecordStockReservationLostUsecase;
import com.flowzati.archone.fulfillment.application.usecase.RecordStockReservedUsecase;
import com.flowzati.archone.messaging.autoconfigure.ConditionalOnIntegrationEventConsumption;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcher;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventHandlersBuilder;
import com.flowzati.archone.support.spring.orchestration.EnabledInTemporalMode;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Temporal 模式：把「庫存已保留」與「保留的貨不夠了」依發生順序交給履約流程。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnIntegrationEventConsumption
@EnabledInTemporalMode
public class TemporalStockReservedEventConsumer {

    private final RecordStockReservedUsecase recordStockReservedUsecase;
    private final RecordStockReservationLostUsecase recordStockReservationLostUsecase;

    public TemporalStockReservedEventConsumer(
            RecordStockReservedUsecase recordStockReservedUsecase,
            RecordStockReservationLostUsecase recordStockReservationLostUsecase) {
        this.recordStockReservedUsecase = recordStockReservedUsecase;
        this.recordStockReservationLostUsecase = recordStockReservationLostUsecase;
    }

    @Bean
    IntegrationEventDispatcher temporalStockReservedDispatcher(IntegrationEventDispatcherFactory factory) {
        return factory.make(
                FulfillmentEventSubscriptions.WORKFLOW_STOCK_RESERVED,
                IntegrationEventHandlersBuilder.forDestination(InventoryEventDestinations.ALLOCATION_EVENTS)
                        .onEvent(
                                OrderStockReservedIntegrationEvent.class, envelope -> onStockReserved(envelope.event()))
                        .onEvent(
                                OrderStockReservationLostIntegrationEvent.class,
                                envelope -> onStockReservationLost(envelope.event()))
                        .build());
    }

    void onStockReserved(OrderStockReservedIntegrationEvent event) {
        recordStockReservedUsecase.execute(new RecordStockReservedCommand(
                event.getStockOperationId(),
                event.getOrderId(),
                event.getOwnerId(),
                event.getFacilityId(),
                event.getMoves().stream()
                        .map(line -> new ReservedStockMoveLine(
                                line.orderLineId(), line.moveId(), line.skuCode(), line.quantity()))
                        .toList(),
                event.getDispatchBy(),
                event.getReleasePriority(),
                event.getReservedAt()));
    }

    void onStockReservationLost(OrderStockReservationLostIntegrationEvent event) {
        recordStockReservationLostUsecase.execute(new RecordStockReservationLostCommand(
                event.getStockOperationId(), event.getOrderId(), event.getLostAt()));
    }
}
