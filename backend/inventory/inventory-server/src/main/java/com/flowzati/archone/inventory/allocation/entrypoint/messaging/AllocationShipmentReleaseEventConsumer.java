package com.flowzati.archone.inventory.allocation.entrypoint.messaging;

import com.flowzati.archone.contracts.outbound.v1.OutboundEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.ShipmentReleasedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentUnreleasedIntegrationEvent;
import com.flowzati.archone.inventory.allocation.application.invocation.AssignStockLocationsCommand;
import com.flowzati.archone.inventory.allocation.application.invocation.UnassignStockLocationsCommand;
import com.flowzati.archone.inventory.allocation.application.usecase.AssignStockLocationsUsecase;
import com.flowzati.archone.inventory.allocation.application.usecase.UnassignStockLocationsUsecase;
import com.flowzati.archone.messaging.autoconfigure.ConditionalOnIntegrationEventConsumption;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcher;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventHandlers;
import com.flowzati.archone.messaging.events.IntegrationEventHandlersBuilder;
import com.flowzati.archone.support.spring.orchestration.EnabledInEventsMode;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Events 模式：出貨單放行後指定儲位，收回後拿掉儲位；Temporal 模式由流程透過 Activity 呼叫同樣的 Usecase。
 *
 * <p>放行與收回用同一個訂閱，同一張訂單的事件才會依發生順序處理。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnIntegrationEventConsumption
@EnabledInEventsMode
public class AllocationShipmentReleaseEventConsumer {

    private final AssignStockLocationsUsecase assignStockLocationsUsecase;
    private final UnassignStockLocationsUsecase unassignStockLocationsUsecase;

    public AllocationShipmentReleaseEventConsumer(
            AssignStockLocationsUsecase assignStockLocationsUsecase,
            UnassignStockLocationsUsecase unassignStockLocationsUsecase) {
        this.assignStockLocationsUsecase = assignStockLocationsUsecase;
        this.unassignStockLocationsUsecase = unassignStockLocationsUsecase;
    }

    @Bean
    IntegrationEventDispatcher allocationShipmentReleaseIntegrationEventDispatcher(
            IntegrationEventDispatcherFactory factory) {
        IntegrationEventHandlers handlers = IntegrationEventHandlersBuilder.forDestination(
                        OutboundEventDestinations.SHIPMENT_EVENTS)
                .onEvent(ShipmentReleasedIntegrationEvent.class, envelope -> onShipmentReleased(envelope.event()))
                .onEvent(ShipmentUnreleasedIntegrationEvent.class, envelope -> onShipmentUnreleased(envelope.event()))
                .build();
        return factory.make(AllocationEventSubscriptions.SHIPMENT_RELEASES, handlers);
    }

    void onShipmentReleased(ShipmentReleasedIntegrationEvent event) {
        assignStockLocationsUsecase.execute(
                new AssignStockLocationsCommand(event.getStockOperationId(), event.getWaveId()));
    }

    void onShipmentUnreleased(ShipmentUnreleasedIntegrationEvent event) {
        unassignStockLocationsUsecase.execute(new UnassignStockLocationsCommand(event.getStockOperationId()));
    }
}
