package com.flowzati.archone.outbound.shipment.entrypoint.messaging;

import com.flowzati.archone.contracts.fulfillment.v1.FulfillmentEventDestinations;
import com.flowzati.archone.contracts.fulfillment.v1.OutboundCancellationRequestedIntegrationEvent;
import com.flowzati.archone.messaging.autoconfigure.ConditionalOnIntegrationEventConsumption;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcher;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventHandlers;
import com.flowzati.archone.messaging.events.IntegrationEventHandlersBuilder;
import com.flowzati.archone.outbound.shipment.application.invocation.RequestOrderShipmentCancellationCommand;
import com.flowzati.archone.outbound.shipment.application.usecase.RequestOrderShipmentCancellationUsecase;
import com.flowzati.archone.support.spring.orchestration.EnabledInEventsMode;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnIntegrationEventConsumption
@EnabledInEventsMode
public class OutboundOrderCancellationRequestEventConsumer {

    private final RequestOrderShipmentCancellationUsecase requestCancellation;

    public OutboundOrderCancellationRequestEventConsumer(RequestOrderShipmentCancellationUsecase requestCancellation) {
        this.requestCancellation = requestCancellation;
    }

    @Bean
    IntegrationEventDispatcher outboundOrderCancellationRequestDispatcher(IntegrationEventDispatcherFactory factory) {
        IntegrationEventHandlers handlers = IntegrationEventHandlersBuilder.forDestination(
                        FulfillmentEventDestinations.CANCELLATION_REQUESTS)
                .onEvent(OutboundCancellationRequestedIntegrationEvent.class, envelope -> {
                    OutboundCancellationRequestedIntegrationEvent event = envelope.event();
                    requestCancellation.request(new RequestOrderShipmentCancellationCommand(
                            event.getRequestId(), event.getOrderId(), event.getRequestedAt(), event.getReason()));
                })
                .build();
        return factory.make(OutboundEventSubscriptions.ORDER_CANCELLATION_REQUESTS, handlers);
    }
}
