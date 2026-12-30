package com.flowzati.archone.inbound.infrastructure.messaging;

import com.flowzati.archone.contracts.inbound.v1.InboundAggregateTypes;
import com.flowzati.archone.contracts.inbound.v1.InboundEventDestinations;
import com.flowzati.archone.contracts.inbound.v1.PutawayConfirmedIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.StockContentionKey;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inbound.application.event.PutawayConfirmed;
import com.flowzati.archone.inbound.application.port.PutawayConfirmedPublisher;
import com.flowzati.archone.messaging.events.AggregateReference;
import com.flowzati.archone.messaging.events.IntegrationEventPublisher;
import com.flowzati.archone.messaging.events.PublicationTarget;
import org.springframework.stereotype.Component;

/** 將上架紀錄轉成對外事件；同一貨主、同一座倉庫的上架依序增加庫存，避免同時新增同一列庫存。 */
@Component
public class PutawayConfirmedIntegrationEventAdapter implements PutawayConfirmedPublisher {

    private final IntegrationEventPublisher integrationEventPublisher;

    public PutawayConfirmedIntegrationEventAdapter(IntegrationEventPublisher integrationEventPublisher) {
        this.integrationEventPublisher = integrationEventPublisher;
    }

    @Override
    public void publish(PutawayConfirmed event) {
        integrationEventPublisher.publish(
                new PutawayConfirmedIntegrationEvent(
                        IdGenerator.nextId(),
                        event.putawayId(),
                        event.inboundOrderId(),
                        event.ownerId(),
                        event.facilityId(),
                        event.locationId(),
                        event.skuCode(),
                        event.inDate(),
                        event.expiryDate(),
                        event.quantity(),
                        event.putAwayBy()),
                new AggregateReference(
                        InboundAggregateTypes.PUTAWAY, event.putawayId().toString()),
                new PublicationTarget(
                        InboundEventDestinations.PUTAWAY_EVENTS,
                        StockContentionKey.of(event.ownerId(), event.facilityId())),
                event.putAwayAt());
    }
}
