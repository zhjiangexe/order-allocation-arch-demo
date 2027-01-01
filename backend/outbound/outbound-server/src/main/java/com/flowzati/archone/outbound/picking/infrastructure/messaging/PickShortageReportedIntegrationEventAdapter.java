package com.flowzati.archone.outbound.picking.infrastructure.messaging;

import com.flowzati.archone.contracts.outbound.v1.OutboundAggregateTypes;
import com.flowzati.archone.contracts.outbound.v1.OutboundEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.PickShortageReportedIntegrationEvent;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.messaging.events.PublicationTarget;
import com.flowzati.archone.outbound.picking.application.event.PickShortageReported;
import com.flowzati.archone.outbound.picking.application.port.PickShortageReportedPublisher;
import org.springframework.stereotype.Component;

/** 把「揀貨時貨少了」轉成對外事件，請庫存停用那一格並找別格的貨。 */
@Component
public class PickShortageReportedIntegrationEventAdapter implements PickShortageReportedPublisher {

    private final IntegrationEventPublisher integrationEventPublisher;

    public PickShortageReportedIntegrationEventAdapter(IntegrationEventPublisher integrationEventPublisher) {
        this.integrationEventPublisher = integrationEventPublisher;
    }

    @Override
    public void publish(PickShortageReported event) {
        integrationEventPublisher.publish(
                new PickShortageReportedIntegrationEvent(
                        IdGenerator.nextId(),
                        event.pickTaskId(),
                        event.shipmentId(),
                        event.stockOperationId(),
                        event.orderId(),
                        event.moveId(),
                        event.sourceLocationId(),
                        event.expiryDate(),
                        event.shortQuantity(),
                        switch (event.reason()) {
                            case NOT_FOUND -> PickShortageReportedIntegrationEvent.Reason.NOT_FOUND;
                            case DAMAGED -> PickShortageReportedIntegrationEvent.Reason.DAMAGED;
                        },
                        event.reportedAt(),
                        event.reportedBy()),
                new AggregateReference(
                        OutboundAggregateTypes.SHIPMENT, event.shipmentId().toString()),
                new PublicationTarget(
                        OutboundEventDestinations.SHIPMENT_EVENTS,
                        event.orderId().toString()),
                event.reportedAt());
    }
}
