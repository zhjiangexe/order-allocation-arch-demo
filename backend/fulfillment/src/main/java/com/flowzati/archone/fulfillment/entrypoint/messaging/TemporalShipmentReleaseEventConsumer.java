package com.flowzati.archone.fulfillment.entrypoint.messaging;

import com.flowzati.archone.contracts.outbound.v1.OutboundEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.ShipmentReleasedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentUnreleasedIntegrationEvent;
import com.flowzati.archone.fulfillment.application.invocation.RecordShipmentReleasedCommand;
import com.flowzati.archone.fulfillment.application.invocation.RecordShipmentUnreleasedCommand;
import com.flowzati.archone.fulfillment.application.usecase.RecordShipmentReleasedUsecase;
import com.flowzati.archone.fulfillment.application.usecase.RecordShipmentUnreleasedUsecase;
import com.flowzati.archone.messaging.autoconfigure.ConditionalOnIntegrationEventConsumption;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcher;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventHandlersBuilder;
import com.flowzati.archone.support.spring.orchestration.EnabledInTemporalMode;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Temporal 模式：把「出貨單已放行」與「出貨單已收回」依發生順序交給履約流程。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnIntegrationEventConsumption
@EnabledInTemporalMode
public class TemporalShipmentReleaseEventConsumer {

    private final RecordShipmentReleasedUsecase releasedUsecase;
    private final RecordShipmentUnreleasedUsecase unreleasedUsecase;

    public TemporalShipmentReleaseEventConsumer(
            RecordShipmentReleasedUsecase releasedUsecase, RecordShipmentUnreleasedUsecase unreleasedUsecase) {
        this.releasedUsecase = releasedUsecase;
        this.unreleasedUsecase = unreleasedUsecase;
    }

    @Bean
    IntegrationEventDispatcher temporalShipmentReleasedDispatcher(IntegrationEventDispatcherFactory factory) {
        return factory.make(
                FulfillmentEventSubscriptions.WORKFLOW_SHIPMENT_RELEASE,
                IntegrationEventHandlersBuilder.forDestination(OutboundEventDestinations.SHIPMENT_EVENTS)
                        .onEvent(
                                ShipmentReleasedIntegrationEvent.class,
                                envelope -> onShipmentReleased(envelope.event()))
                        .onEvent(
                                ShipmentUnreleasedIntegrationEvent.class,
                                envelope -> onShipmentUnreleased(envelope.event()))
                        .build());
    }

    void onShipmentReleased(ShipmentReleasedIntegrationEvent event) {
        releasedUsecase.execute(new RecordShipmentReleasedCommand(
                event.getOrderId(), event.getShipmentId(), event.getWaveId(), event.getReleasedAt()));
    }

    void onShipmentUnreleased(ShipmentUnreleasedIntegrationEvent event) {
        unreleasedUsecase.execute(new RecordShipmentUnreleasedCommand(
                event.getOrderId(), event.getShipmentId(), event.getWaveId(), event.getUnreleasedAt()));
    }
}
