package com.flowzati.archone.ordering.entrypoint.messaging;

import com.flowzati.archone.contracts.inventory.v1.InventoryEventDestinations;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservedIntegrationEvent;
import com.flowzati.archone.messaging.autoconfigure.ConditionalOnIntegrationEventConsumption;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcher;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventHandlers;
import com.flowzati.archone.messaging.events.IntegrationEventHandlersBuilder;
import com.flowzati.archone.ordering.application.invocation.RecordOrderAllocationCommand;
import com.flowzati.archone.ordering.application.usecase.RecordOrderAllocationUsecase;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 庫存保留整張單的數量後，訂單就算已分配；從哪個儲位拿是倉內的事，訂單不需要知道。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnIntegrationEventConsumption
public class OrderingAllocationResultEventConsumer {

    private final RecordOrderAllocationUsecase recordOrderAllocationUsecase;

    public OrderingAllocationResultEventConsumer(RecordOrderAllocationUsecase recordOrderAllocationUsecase) {
        this.recordOrderAllocationUsecase = recordOrderAllocationUsecase;
    }

    @Bean
    IntegrationEventDispatcher orderingAllocationResultIntegrationEventDispatcher(
            IntegrationEventDispatcherFactory factory) {
        IntegrationEventHandlers handlers = IntegrationEventHandlersBuilder.forDestination(
                        InventoryEventDestinations.ALLOCATION_EVENTS)
                .onEvent(OrderStockReservedIntegrationEvent.class, envelope -> onStockReserved(envelope.event()))
                .build();
        return factory.make(OrderingEventSubscriptions.ALLOCATION_RESULTS, handlers);
    }

    void onStockReserved(OrderStockReservedIntegrationEvent event) {
        recordOrderAllocationUsecase.execute(
                new RecordOrderAllocationCommand(event.getOrderId(), event.getReservedAt()));
    }
}
