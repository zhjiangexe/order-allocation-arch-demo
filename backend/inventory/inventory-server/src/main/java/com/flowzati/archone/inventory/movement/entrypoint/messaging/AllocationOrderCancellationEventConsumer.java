package com.flowzati.archone.inventory.movement.entrypoint.messaging;

import com.flowzati.archone.contracts.ordering.v1.OrderCancelledIntegrationEvent;
import com.flowzati.archone.contracts.ordering.v1.OrderingEventDestinations;
import com.flowzati.archone.inventory.movement.application.invocation.CancelSourceStockMovementsCommand;
import com.flowzati.archone.inventory.movement.application.usecase.CancelSourceStockMovementsUsecase;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationSource;
import com.flowzati.archone.messaging.autoconfigure.ConditionalOnIntegrationEventConsumption;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcher;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventHandlers;
import com.flowzati.archone.messaging.events.IntegrationEventHandlersBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 兩種模式都一樣：訂單取消後放掉還沒指定儲位的庫存；已指定儲位的由 {@link ShipmentCancellationEventConsumer} 處理。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnIntegrationEventConsumption
public class AllocationOrderCancellationEventConsumer {

    private final CancelSourceStockMovementsUsecase cancelMovementsUsecase;

    public AllocationOrderCancellationEventConsumer(CancelSourceStockMovementsUsecase cancelMovementsUsecase) {
        this.cancelMovementsUsecase = cancelMovementsUsecase;
    }

    @Bean
    IntegrationEventDispatcher allocationOrderCancellationIntegrationEventDispatcher(
            IntegrationEventDispatcherFactory factory) {
        IntegrationEventHandlers handlers = IntegrationEventHandlersBuilder.forDestination(
                        OrderingEventDestinations.ORDER_EVENTS)
                .onEvent(OrderCancelledIntegrationEvent.class, envelope -> onOrderCancelled(envelope.event()))
                .build();
        return factory.make(MovementEventSubscriptions.ORDER_CANCELLATIONS, handlers);
    }

    void onOrderCancelled(OrderCancelledIntegrationEvent event) {
        cancelMovementsUsecase.execute(new CancelSourceStockMovementsCommand(
                StockOperationSource.primaryOrder(event.getOrderId().toString())));
    }
}
