package com.flowzati.archone.inventory.movement.entrypoint.messaging;

import com.flowzati.archone.contracts.inbound.v1.InboundEventDestinations;
import com.flowzati.archone.contracts.inbound.v1.PutawayConfirmedIntegrationEvent;
import com.flowzati.archone.foundation.configuration.FulfillmentOrchestrationMode;
import com.flowzati.archone.inventory.movement.application.invocation.ConfirmStockReceiptCommand;
import com.flowzati.archone.inventory.movement.application.usecase.ConfirmStockReceiptUsecase;
import com.flowzati.archone.messaging.autoconfigure.ConditionalOnIntegrationEventConsumption;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcher;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventHandlers;
import com.flowzati.archone.messaging.events.IntegrationEventHandlersBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Events 模式：貨已上架，增加庫存。上架紀錄編號就是收貨編號，重送時不會重複增加。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnIntegrationEventConsumption
@ConditionalOnProperty(
        name = FulfillmentOrchestrationMode.ORCHESTRATION_MODE,
        havingValue = FulfillmentOrchestrationMode.EVENTS,
        matchIfMissing = true)
public class PutawayConfirmedEventConsumer {

    private final ConfirmStockReceiptUsecase confirmStockReceiptUsecase;

    public PutawayConfirmedEventConsumer(ConfirmStockReceiptUsecase confirmStockReceiptUsecase) {
        this.confirmStockReceiptUsecase = confirmStockReceiptUsecase;
    }

    @Bean
    IntegrationEventDispatcher inventoryPutawayIntegrationEventDispatcher(IntegrationEventDispatcherFactory factory) {
        IntegrationEventHandlers handlers = IntegrationEventHandlersBuilder.forDestination(
                        InboundEventDestinations.PUTAWAY_EVENTS)
                .onEvent(PutawayConfirmedIntegrationEvent.class, envelope -> onPutawayConfirmed(envelope.event()))
                .build();
        return factory.make(MovementEventSubscriptions.PUTAWAYS, handlers);
    }

    void onPutawayConfirmed(PutawayConfirmedIntegrationEvent event) {
        confirmStockReceiptUsecase.execute(new ConfirmStockReceiptCommand(
                event.getPutawayId(),
                event.getOwnerId(),
                event.getFacilityId(),
                event.getLocationId(),
                event.getSku(),
                event.getInDate(),
                event.getExpiryDate(),
                event.getQuantity()));
    }
}
