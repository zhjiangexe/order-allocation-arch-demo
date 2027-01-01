package com.flowzati.archone.inventory.allocation.entrypoint.messaging;

import com.flowzati.archone.contracts.outbound.v1.OutboundEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.PickShortageReportedIntegrationEvent;
import com.flowzati.archone.inventory.allocation.application.invocation.ReportPickShortageCommand;
import com.flowzati.archone.inventory.allocation.application.usecase.ReportPickShortageUsecase;
import com.flowzati.archone.inventory.movement.domain.enums.PickShortageReason;
import com.flowzati.archone.messaging.autoconfigure.ConditionalOnIntegrationEventConsumption;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcher;
import com.flowzati.archone.messaging.events.IntegrationEventDispatcherFactory;
import com.flowzati.archone.messaging.events.IntegrationEventHandlers;
import com.flowzati.archone.messaging.events.IntegrationEventHandlersBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 兩種模式都一樣：揀貨時貨少了，停用那一格並找別格的貨。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnIntegrationEventConsumption
public class AllocationPickShortageEventConsumer {

    private final ReportPickShortageUsecase reportPickShortageUsecase;

    public AllocationPickShortageEventConsumer(ReportPickShortageUsecase reportPickShortageUsecase) {
        this.reportPickShortageUsecase = reportPickShortageUsecase;
    }

    @Bean
    IntegrationEventDispatcher allocationPickShortageIntegrationEventDispatcher(
            IntegrationEventDispatcherFactory factory) {
        IntegrationEventHandlers handlers = IntegrationEventHandlersBuilder.forDestination(
                        OutboundEventDestinations.SHIPMENT_EVENTS)
                .onEvent(
                        PickShortageReportedIntegrationEvent.class,
                        envelope -> onPickShortageReported(envelope.event()))
                .build();
        return factory.make(AllocationEventSubscriptions.PICK_SHORTAGES, handlers);
    }

    void onPickShortageReported(PickShortageReportedIntegrationEvent event) {
        reportPickShortageUsecase.execute(new ReportPickShortageCommand(
                event.getPickTaskId(),
                event.getStockOperationId(),
                event.getStockMoveId(),
                event.getSourceLocationId(),
                event.getExpiryDate(),
                event.getShortQuantity(),
                switch (event.getReason()) {
                    case NOT_FOUND -> PickShortageReason.NOT_FOUND;
                    case DAMAGED -> PickShortageReason.DAMAGED;
                },
                event.getReportedAt(),
                event.getReportedBy()));
    }
}
