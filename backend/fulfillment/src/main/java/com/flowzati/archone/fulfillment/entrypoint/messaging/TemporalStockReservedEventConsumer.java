package com.flowzati.archone.fulfillment.entrypoint.messaging;

import com.flowzati.archone.contracts.inventory.v1.InventoryEventDestinations;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservedIntegrationEvent;
import com.flowzati.archone.fulfillment.application.invocation.RecordStockReservedCommand;
import com.flowzati.archone.fulfillment.application.invocation.ReservedStockMoveLine;
import com.flowzati.archone.fulfillment.application.usecase.RecordStockReservedUsecase;
import com.flowzati.archone.messaging.autoconfigure.ConditionalOnIntegrationEventConsumption;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcher;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventHandlersBuilder;
import com.flowzati.archone.support.spring.orchestration.EnabledInTemporalMode;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Temporal 模式：把「庫存已保留」交給履約流程。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnIntegrationEventConsumption
@EnabledInTemporalMode
public class TemporalStockReservedEventConsumer {

    private final RecordStockReservedUsecase usecase;

    public TemporalStockReservedEventConsumer(RecordStockReservedUsecase usecase) {
        this.usecase = usecase;
    }

    @Bean
    IntegrationEventDispatcher temporalStockReservedDispatcher(IntegrationEventDispatcherFactory factory) {
        return factory.make(
                FulfillmentEventSubscriptions.WORKFLOW_STOCK_RESERVED,
                IntegrationEventHandlersBuilder.forDestination(InventoryEventDestinations.ALLOCATION_EVENTS)
                        .onEvent(
                                OrderStockReservedIntegrationEvent.class, envelope -> onStockReserved(envelope.event()))
                        .build());
    }

    void onStockReserved(OrderStockReservedIntegrationEvent event) {
        usecase.execute(new RecordStockReservedCommand(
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
}
