package com.flowzati.archone.fulfillment.entrypoint.messaging;

import com.flowzati.archone.contracts.outbound.v1.OutboundEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.ShipmentReleasedIntegrationEvent;
import com.flowzati.archone.fulfillment.application.invocation.RecordShipmentReleasedCommand;
import com.flowzati.archone.fulfillment.application.usecase.RecordShipmentReleasedUsecase;
import com.flowzati.archone.messaging.autoconfigure.ConditionalOnIntegrationEventConsumption;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcher;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventHandlersBuilder;
import com.flowzati.archone.support.spring.orchestration.EnabledInTemporalMode;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Temporal 模式：把「出貨單已放行」交給履約流程。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnIntegrationEventConsumption
@EnabledInTemporalMode
public class TemporalShipmentReleasedEventConsumer {

    private final RecordShipmentReleasedUsecase usecase;

    public TemporalShipmentReleasedEventConsumer(RecordShipmentReleasedUsecase usecase) {
        this.usecase = usecase;
    }

    @Bean
    IntegrationEventDispatcher temporalShipmentReleasedDispatcher(IntegrationEventDispatcherFactory factory) {
        return factory.make(
                FulfillmentEventSubscriptions.WORKFLOW_SHIPMENT_RELEASE,
                IntegrationEventHandlersBuilder.forDestination(OutboundEventDestinations.SHIPMENT_EVENTS)
                        .onEvent(
                                ShipmentReleasedIntegrationEvent.class,
                                envelope -> onShipmentReleased(envelope.event()))
                        .build());
    }

    void onShipmentReleased(ShipmentReleasedIntegrationEvent event) {
        usecase.execute(
                new RecordShipmentReleasedCommand(event.getOrderId(), event.getShipmentId(), event.getReleasedAt()));
    }
}
