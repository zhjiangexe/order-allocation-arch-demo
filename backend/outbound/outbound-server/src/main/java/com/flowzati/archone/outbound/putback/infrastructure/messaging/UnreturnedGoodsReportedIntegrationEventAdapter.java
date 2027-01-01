package com.flowzati.archone.outbound.putback.infrastructure.messaging;

import com.flowzati.archone.contracts.outbound.v1.OutboundAggregateTypes;
import com.flowzati.archone.contracts.outbound.v1.OutboundEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.UnreturnedGoodsReportedIntegrationEvent;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.messaging.events.PublicationTarget;
import com.flowzati.archone.outbound.putback.application.event.UnreturnedGoodsReported;
import com.flowzati.archone.outbound.putback.application.port.UnreturnedGoodsReportedPublisher;
import org.springframework.stereotype.Component;

/** 把「取消的貨找不到或放不回去」轉成對外事件；與出貨單取消送到同一個分割區，庫存才會先收到取消。 */
@Component
public class UnreturnedGoodsReportedIntegrationEventAdapter implements UnreturnedGoodsReportedPublisher {

    private final IntegrationEventPublisher integrationEventPublisher;

    public UnreturnedGoodsReportedIntegrationEventAdapter(IntegrationEventPublisher integrationEventPublisher) {
        this.integrationEventPublisher = integrationEventPublisher;
    }

    @Override
    public void publish(UnreturnedGoodsReported event) {
        integrationEventPublisher.publish(
                new UnreturnedGoodsReportedIntegrationEvent(
                        IdGenerator.nextId(),
                        event.reportId(),
                        event.shipmentId(),
                        event.stockOperationId(),
                        event.orderId(),
                        event.pickTaskId(),
                        event.quantity(),
                        event.reason(),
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
