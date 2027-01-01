package com.flowzati.archone.bootstrap.configuration;

import com.flowzati.archone.contracts.fulfillment.v1.OrderingCancellationRequestedIntegrationEvent;
import com.flowzati.archone.contracts.fulfillment.v1.OutboundCancellationRequestedIntegrationEvent;
import com.flowzati.archone.contracts.inbound.v1.PutawayConfirmedIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OrderAllocationCommittedIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservationLostIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OrderStockReservedIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.OutboundMovementsCompletedIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.PickShortageReassignedIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.PickShortageWaitingIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.StockAvailabilityIncreasedIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.StockOperationLifecycleIntegrationEvent;
import com.flowzati.archone.contracts.inventory.v1.StockReceiptConfirmedIntegrationEvent;
import com.flowzati.archone.contracts.ordering.v1.OrderCancelledIntegrationEvent;
import com.flowzati.archone.contracts.ordering.v1.OrderPlacedIntegrationEvent;
import com.flowzati.archone.contracts.ordering.v1.OrderingCancellationRequestResolvedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.OutboundCancellationRequestResolvedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.PickShortageReportedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.PutbackConfirmedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentCancelledIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentHandedOverIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentReleasedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentUnreleasedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.UnreturnedGoodsReportedIntegrationEvent;
import com.flowzati.archone.messaging.events.IntegrationEventNameMapping;
import com.flowzati.archone.messaging.events.MapBasedIntegrationEventNameMapping;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Shared producer/consumer allow-list for stable Integration Event wire types. */
@Configuration(proxyBeanMethods = false)
public class IntegrationEventContractConfiguration {

    @Bean
    IntegrationEventNameMapping bootstrapIntegrationEventNameMapping() {
        return MapBasedIntegrationEventNameMapping.builder()
                .map(
                        OrderAllocationCommittedIntegrationEvent.class,
                        OrderAllocationCommittedIntegrationEvent.EVENT_TYPE,
                        OrderAllocationCommittedIntegrationEvent.CONTRACT_VERSION)
                .map(
                        OrderPlacedIntegrationEvent.class,
                        OrderPlacedIntegrationEvent.EVENT_TYPE,
                        OrderPlacedIntegrationEvent.CONTRACT_VERSION)
                .map(
                        OrderCancelledIntegrationEvent.class,
                        OrderCancelledIntegrationEvent.EVENT_TYPE,
                        OrderCancelledIntegrationEvent.CONTRACT_VERSION)
                .map(
                        StockAvailabilityIncreasedIntegrationEvent.class,
                        StockAvailabilityIncreasedIntegrationEvent.EVENT_TYPE,
                        StockAvailabilityIncreasedIntegrationEvent.CONTRACT_VERSION)
                .map(
                        StockReceiptConfirmedIntegrationEvent.class,
                        StockReceiptConfirmedIntegrationEvent.EVENT_TYPE,
                        StockReceiptConfirmedIntegrationEvent.CONTRACT_VERSION)
                .map(
                        StockOperationLifecycleIntegrationEvent.class,
                        StockOperationLifecycleIntegrationEvent.EVENT_TYPE,
                        StockOperationLifecycleIntegrationEvent.CONTRACT_VERSION)
                .map(
                        ShipmentCancelledIntegrationEvent.class,
                        ShipmentCancelledIntegrationEvent.EVENT_TYPE,
                        ShipmentCancelledIntegrationEvent.CONTRACT_VERSION)
                .map(
                        OutboundCancellationRequestedIntegrationEvent.class,
                        OutboundCancellationRequestedIntegrationEvent.EVENT_TYPE,
                        OutboundCancellationRequestedIntegrationEvent.CONTRACT_VERSION)
                .map(
                        OutboundCancellationRequestResolvedIntegrationEvent.class,
                        OutboundCancellationRequestResolvedIntegrationEvent.EVENT_TYPE,
                        OutboundCancellationRequestResolvedIntegrationEvent.CONTRACT_VERSION)
                .map(
                        OrderingCancellationRequestedIntegrationEvent.class,
                        OrderingCancellationRequestedIntegrationEvent.EVENT_TYPE,
                        OrderingCancellationRequestedIntegrationEvent.CONTRACT_VERSION)
                .map(
                        OrderingCancellationRequestResolvedIntegrationEvent.class,
                        OrderingCancellationRequestResolvedIntegrationEvent.EVENT_TYPE,
                        OrderingCancellationRequestResolvedIntegrationEvent.CONTRACT_VERSION)
                .map(
                        ShipmentHandedOverIntegrationEvent.class,
                        ShipmentHandedOverIntegrationEvent.EVENT_TYPE,
                        ShipmentHandedOverIntegrationEvent.CONTRACT_VERSION)
                .map(
                        OutboundMovementsCompletedIntegrationEvent.class,
                        OutboundMovementsCompletedIntegrationEvent.EVENT_TYPE,
                        OutboundMovementsCompletedIntegrationEvent.CONTRACT_VERSION)
                .map(
                        PutawayConfirmedIntegrationEvent.class,
                        PutawayConfirmedIntegrationEvent.EVENT_TYPE,
                        PutawayConfirmedIntegrationEvent.CONTRACT_VERSION)
                .map(
                        OrderStockReservedIntegrationEvent.class,
                        OrderStockReservedIntegrationEvent.EVENT_TYPE,
                        OrderStockReservedIntegrationEvent.CONTRACT_VERSION)
                .map(
                        OrderStockReservationLostIntegrationEvent.class,
                        OrderStockReservationLostIntegrationEvent.EVENT_TYPE,
                        OrderStockReservationLostIntegrationEvent.CONTRACT_VERSION)
                .map(
                        ShipmentReleasedIntegrationEvent.class,
                        ShipmentReleasedIntegrationEvent.EVENT_TYPE,
                        ShipmentReleasedIntegrationEvent.CONTRACT_VERSION)
                .map(
                        ShipmentUnreleasedIntegrationEvent.class,
                        ShipmentUnreleasedIntegrationEvent.EVENT_TYPE,
                        ShipmentUnreleasedIntegrationEvent.CONTRACT_VERSION)
                .map(
                        PutbackConfirmedIntegrationEvent.class,
                        PutbackConfirmedIntegrationEvent.EVENT_TYPE,
                        PutbackConfirmedIntegrationEvent.CONTRACT_VERSION)
                .map(
                        UnreturnedGoodsReportedIntegrationEvent.class,
                        UnreturnedGoodsReportedIntegrationEvent.EVENT_TYPE,
                        UnreturnedGoodsReportedIntegrationEvent.CONTRACT_VERSION)
                .map(
                        PickShortageReportedIntegrationEvent.class,
                        PickShortageReportedIntegrationEvent.EVENT_TYPE,
                        PickShortageReportedIntegrationEvent.CONTRACT_VERSION)
                .map(
                        PickShortageWaitingIntegrationEvent.class,
                        PickShortageWaitingIntegrationEvent.EVENT_TYPE,
                        PickShortageWaitingIntegrationEvent.CONTRACT_VERSION)
                .map(
                        PickShortageReassignedIntegrationEvent.class,
                        PickShortageReassignedIntegrationEvent.EVENT_TYPE,
                        PickShortageReassignedIntegrationEvent.CONTRACT_VERSION)
                .build();
    }
}
