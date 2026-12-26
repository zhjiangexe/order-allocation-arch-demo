package com.flowzati.archone.inbound.entrypoint.messaging;

import com.flowzati.archone.contracts.inbound.v1.InboundEventDestinations;
import com.flowzati.archone.contracts.inbound.v1.PutawayConfirmedIntegrationEvent;
import com.flowzati.archone.foundation.configuration.FulfillmentOrchestrationMode;
import com.flowzati.archone.inbound.application.invocation.RequestStockUpdateCommand;
import com.flowzati.archone.inbound.application.usecase.RequestStockUpdateUsecase;
import com.flowzati.archone.messaging.autoconfigure.ConditionalOnIntegrationEventConsumption;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcher;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventHandlersBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Temporal 模式：貨已上架，把上架紀錄交給庫存更新流程。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnIntegrationEventConsumption
@ConditionalOnProperty(
        name = FulfillmentOrchestrationMode.ORCHESTRATION_MODE,
        havingValue = FulfillmentOrchestrationMode.TEMPORAL)
public class TemporalPutawayConfirmedEventConsumer {

    private final RequestStockUpdateUsecase requestStockUpdateUsecase;

    public TemporalPutawayConfirmedEventConsumer(RequestStockUpdateUsecase requestStockUpdateUsecase) {
        this.requestStockUpdateUsecase = requestStockUpdateUsecase;
    }

    @Bean
    IntegrationEventDispatcher temporalPutawayConfirmedDispatcher(IntegrationEventDispatcherFactory factory) {
        return factory.make(
                InboundEventSubscriptions.WORKFLOW_PUTAWAYS,
                IntegrationEventHandlersBuilder.forDestination(InboundEventDestinations.PUTAWAY_EVENTS)
                        .onEvent(
                                PutawayConfirmedIntegrationEvent.class,
                                envelope -> onPutawayConfirmed(envelope.event()))
                        .build());
    }

    void onPutawayConfirmed(PutawayConfirmedIntegrationEvent event) {
        requestStockUpdateUsecase.request(new RequestStockUpdateCommand(event.getPutawayId()));
    }
}
