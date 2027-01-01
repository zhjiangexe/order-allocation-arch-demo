package com.flowzati.archone.outbound.picking.entrypoint.messaging;

import com.flowzati.archone.contracts.inventory.v1.InventoryEventDestinations;
import com.flowzati.archone.contracts.inventory.v1.PickShortageReassignedIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.PickShortageWaitingIntegrationEvent;
import com.flowzati.archone.messaging.autoconfigure.ConditionalOnIntegrationEventConsumption;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcher;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventHandlers;
import com.flowzati.archone.messaging.events.IntegrationEventHandlersBuilder;
import com.flowzati.archone.outbound.picking.application.invocation.MarkPickShortageWaitingCommand;
import com.flowzati.archone.outbound.picking.application.invocation.ReassignPickShortageCommand;
import com.flowzati.archone.outbound.picking.application.usecase.MarkPickShortageWaitingUsecase;
import com.flowzati.archone.outbound.picking.application.usecase.ReassignPickShortageUsecase;
import com.flowzati.archone.outbound.shipment.entrypoint.messaging.OutboundEventSubscriptions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 兩種模式都一樣：收到庫存的回覆，缺的數量改從哪裡拿，或要等補貨。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnIntegrationEventConsumption
public class PickShortageEventConsumer {

    private final ReassignPickShortageUsecase reassignPickShortageUsecase;
    private final MarkPickShortageWaitingUsecase markPickShortageWaitingUsecase;

    public PickShortageEventConsumer(
            ReassignPickShortageUsecase reassignPickShortageUsecase,
            MarkPickShortageWaitingUsecase markPickShortageWaitingUsecase) {
        this.reassignPickShortageUsecase = reassignPickShortageUsecase;
        this.markPickShortageWaitingUsecase = markPickShortageWaitingUsecase;
    }

    @Bean
    IntegrationEventDispatcher outboundPickShortageIntegrationEventDispatcher(
            IntegrationEventDispatcherFactory factory) {
        IntegrationEventHandlers handlers = IntegrationEventHandlersBuilder.forDestination(
                        InventoryEventDestinations.ALLOCATION_EVENTS)
                .onEvent(PickShortageReassignedIntegrationEvent.class, envelope -> onReassigned(envelope.event()))
                .onEvent(PickShortageWaitingIntegrationEvent.class, envelope -> onWaiting(envelope.event()))
                .build();
        return factory.make(OutboundEventSubscriptions.PICK_SHORTAGES, handlers);
    }

    void onReassigned(PickShortageReassignedIntegrationEvent event) {
        reassignPickShortageUsecase.handle(new ReassignPickShortageCommand(
                event.getPickTaskId(),
                event.getPicks().stream()
                        .map(pick -> new ReassignPickShortageCommand.Pick(
                                pick.locationId(), pick.quantity(), pick.expiryDate(), pick.mixedExpiry()))
                        .toList()));
    }

    void onWaiting(PickShortageWaitingIntegrationEvent event) {
        markPickShortageWaitingUsecase.handle(new MarkPickShortageWaitingCommand(event.getPickTaskId()));
    }
}
