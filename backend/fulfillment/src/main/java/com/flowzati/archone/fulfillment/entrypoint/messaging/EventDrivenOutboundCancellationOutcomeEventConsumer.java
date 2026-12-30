package com.flowzati.archone.fulfillment.entrypoint.messaging;

import com.flowzati.archone.contracts.outbound.v1.OutboundCancellationRequestResolvedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.OutboundEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.ShipmentCancelledIntegrationEvent;
import com.flowzati.archone.fulfillment.application.enums.OutboundCancellationOutcome;
import com.flowzati.archone.fulfillment.application.invocation.OutboundCancellationOutcomeCommand;
import com.flowzati.archone.fulfillment.application.usecase.HandleOutboundCancellationOutcomeUsecase;
import com.flowzati.archone.messaging.autoconfigure.ConditionalOnIntegrationEventConsumption;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcher;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventHandlersBuilder;
import com.flowzati.archone.support.spring.orchestration.EnabledInEventsMode;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Events 模式：Outbound 回報的取消結果（出貨單已取消，或取消請求已處理）推進取消流程。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnIntegrationEventConsumption
@EnabledInEventsMode
public class EventDrivenOutboundCancellationOutcomeEventConsumer {

    private final HandleOutboundCancellationOutcomeUsecase usecase;

    public EventDrivenOutboundCancellationOutcomeEventConsumer(HandleOutboundCancellationOutcomeUsecase usecase) {
        this.usecase = usecase;
    }

    @Bean
    IntegrationEventDispatcher cancellationOutboundResultDispatcher(IntegrationEventDispatcherFactory factory) {
        return factory.make(
                FulfillmentEventSubscriptions.CANCELLATION_OUTBOUND_RESULTS,
                IntegrationEventHandlersBuilder.forDestination(OutboundEventDestinations.SHIPMENT_EVENTS)
                        .onEvent(
                                ShipmentCancelledIntegrationEvent.class,
                                envelope -> onShipmentCancelled(envelope.event()))
                        .onEvent(
                                OutboundCancellationRequestResolvedIntegrationEvent.class,
                                envelope -> onCancellationRequestResolved(envelope.event()))
                        .build());
    }

    void onShipmentCancelled(ShipmentCancelledIntegrationEvent event) {
        usecase.handle(new OutboundCancellationOutcomeCommand(
                event.getCancellationRequestId(),
                event.getOrderId(),
                event.getCancellationRequestedAt(),
                event.getCancellationReason(),
                OutboundCancellationOutcome.SHIPMENT_CANCELLED));
    }

    void onCancellationRequestResolved(OutboundCancellationRequestResolvedIntegrationEvent event) {
        usecase.handle(new OutboundCancellationOutcomeCommand(
                event.getRequestId(),
                event.getOrderId(),
                event.getRequestedAt(),
                event.getReason(),
                OutboundCancellationOutcome.valueOf(event.getOutcome().name())));
    }
}
