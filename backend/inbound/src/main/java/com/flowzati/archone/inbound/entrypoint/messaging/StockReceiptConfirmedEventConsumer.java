package com.flowzati.archone.inbound.entrypoint.messaging;

import com.flowzati.archone.contracts.inventory.v1.InventoryEventDestinations;
import com.flowzati.archone.contracts.inventory.v1.StockReceiptConfirmedIntegrationEvent;
import com.flowzati.archone.foundation.configuration.FulfillmentOrchestrationMode;
import com.flowzati.archone.inbound.application.invocation.MarkPutawayStockedCommand;
import com.flowzati.archone.inbound.application.usecase.MarkPutawayStockedUsecase;
import com.flowzati.archone.messaging.autoconfigure.ConditionalOnIntegrationEventConsumption;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcher;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventHandlers;
import com.flowzati.archone.messaging.events.IntegrationEventHandlersBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Events 模式：庫存已增加，標示上架紀錄已入庫存。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnIntegrationEventConsumption
@ConditionalOnProperty(
        name = FulfillmentOrchestrationMode.ORCHESTRATION_MODE,
        havingValue = FulfillmentOrchestrationMode.EVENTS,
        matchIfMissing = true)
public class StockReceiptConfirmedEventConsumer {

    private final MarkPutawayStockedUsecase markPutawayStockedUsecase;

    public StockReceiptConfirmedEventConsumer(MarkPutawayStockedUsecase markPutawayStockedUsecase) {
        this.markPutawayStockedUsecase = markPutawayStockedUsecase;
    }

    @Bean
    IntegrationEventDispatcher inboundStockReceiptIntegrationEventDispatcher(
            IntegrationEventDispatcherFactory factory) {
        IntegrationEventHandlers handlers = IntegrationEventHandlersBuilder.forDestination(
                        InventoryEventDestinations.STOCK_RECEIPT_EVENTS)
                .onEvent(
                        StockReceiptConfirmedIntegrationEvent.class,
                        envelope -> onStockReceiptConfirmed(envelope.event()))
                .build();
        return factory.make(InboundEventSubscriptions.STOCK_RECEIPT_RESULTS, handlers);
    }

    void onStockReceiptConfirmed(StockReceiptConfirmedIntegrationEvent event) {
        markPutawayStockedUsecase.mark(new MarkPutawayStockedCommand(event.getReceiptId()));
    }
}
