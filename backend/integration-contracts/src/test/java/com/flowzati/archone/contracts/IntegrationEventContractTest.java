package com.flowzati.archone.contracts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class IntegrationEventContractTest {

    private static final UUID EVENT_ID = new UUID(0, 1);
    private static final UUID ORDER_ID = new UUID(0, 2);
    private static final UUID ALLOCATION_ID = new UUID(0, 6);
    private static final UUID ORDER_LINE_ID = new UUID(0, 7);
    private static final UUID MOVE_ID = new UUID(0, 8);
    private static final UUID STOCK_QUANT_ID = new UUID(0, 12);
    private static final UUID STOCK_OPERATION_TYPE_ID = new UUID(0, 13);
    private static final UUID SOURCE_LOCATION_ID = new UUID(0, 14);
    private static final UUID DESTINATION_LOCATION_ID = new UUID(0, 15);
    private static final Instant OCCURRED_AT = Instant.parse("2026-08-07T00:00:00Z");

    @Test
    void keepsLifecycleEventIdentityAndTimesExplicit() {
        var placed = new OrderPlacedIntegrationEvent(EVENT_ID, ORDER_ID, OCCURRED_AT);
        var cancelled = new OrderCancelledIntegrationEvent(EVENT_ID, ORDER_ID, OCCURRED_AT);

        assertThat(placed.getEventId()).isEqualTo(EVENT_ID);
        assertThat(placed.getOrderId()).isEqualTo(ORDER_ID);
        assertThat(placed.getReceivedAt()).isEqualTo(OCCURRED_AT);
        assertThat(cancelled.getCancelledAt()).isEqualTo(OCCURRED_AT);
    }

    @Test
    void validatesInventoryAvailabilityContractAtItsBoundary() {
        UUID ownerId = new UUID(0, 3);
        UUID facilityId = new UUID(0, 4);
        UUID locationId = new UUID(0, 5);
        var event =
                new StockAvailabilityIncreasedIntegrationEvent(EVENT_ID, ownerId, facilityId, locationId, "SKU-1", 3);

        assertThat(event.getOwnerId()).isEqualTo(ownerId);
        assertThat(event.getFacilityId()).isEqualTo(facilityId);
        assertThat(event.getLocationId()).isEqualTo(locationId);
        assertThat(event.getSku()).isEqualTo("SKU-1");
        assertThat(event.getQuantity()).isEqualTo(3);
        assertThatThrownBy(() -> new StockAvailabilityIncreasedIntegrationEvent(
                        EVENT_ID, ownerId, facilityId, locationId, "SKU-1", 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void stockReceiptConfirmationRequiresAReceiptIdAndPositiveQuantity() {
        UUID receiptId = new UUID(0, 16);
        UUID ownerId = new UUID(0, 3);
        UUID facilityId = new UUID(0, 4);
        UUID locationId = new UUID(0, 5);

        assertThatThrownBy(() -> new StockReceiptConfirmedIntegrationEvent(
                        EVENT_ID, null, ownerId, facilityId, locationId, "SKU-1", 3))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StockReceiptConfirmedIntegrationEvent(
                        EVENT_ID, receiptId, ownerId, facilityId, locationId, "SKU-1", 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void listsOnePickPerLocationAndExpiryDate() {
        UUID shelf = new UUID(0, 31);
        UUID otherShelf = new UUID(0, 32);
        LocalDate march = LocalDate.of(2027, 3, 1);
        LocalDate june = LocalDate.of(2027, 6, 1);
        var event = new OrderAllocationCommittedIntegrationEvent(
                EVENT_ID,
                ALLOCATION_ID,
                ORDER_ID,
                new UUID(0, 3),
                new UUID(0, 4),
                STOCK_OPERATION_TYPE_ID,
                SOURCE_LOCATION_ID,
                DESTINATION_LOCATION_ID,
                List.of(new OrderAllocationCommittedIntegrationEvent.AssignedMove(
                        ORDER_LINE_ID,
                        MOVE_ID,
                        "SKU-1",
                        10,
                        List.of(
                                new OrderAllocationCommittedIntegrationEvent.BatchPick(
                                        new UUID(0, 41), shelf, 1, march, false),
                                new OrderAllocationCommittedIntegrationEvent.BatchPick(
                                        new UUID(0, 42), shelf, 2, march, true),
                                new OrderAllocationCommittedIntegrationEvent.BatchPick(
                                        new UUID(0, 43), shelf, 3, june, true),
                                new OrderAllocationCommittedIntegrationEvent.BatchPick(
                                        new UUID(0, 44), otherShelf, 4, june, false)))),
                OCCURRED_AT.plusSeconds(3600),
                80,
                OCCURRED_AT,
                null);

        // 同一個儲位同一個效期的兩批合成一筆；只要其中一批要分辨效期，整筆都要。
        assertThat(event.picksByLocation())
                .containsExactly(
                        new OrderAllocationCommittedIntegrationEvent.LocationPick(
                                ORDER_LINE_ID, MOVE_ID, "SKU-1", shelf, 3, march, true),
                        new OrderAllocationCommittedIntegrationEvent.LocationPick(
                                ORDER_LINE_ID, MOVE_ID, "SKU-1", shelf, 3, june, true),
                        new OrderAllocationCommittedIntegrationEvent.LocationPick(
                                ORDER_LINE_ID, MOVE_ID, "SKU-1", otherShelf, 4, june, false));
    }

    @Test
    void providesACompleteStandaloneFulfillmentHandoff() {
        UUID ownerId = new UUID(0, 3);
        UUID facilityId = new UUID(0, 4);
        Instant dispatchBy = OCCURRED_AT.plusSeconds(3600);
        var event = new OrderAllocationCommittedIntegrationEvent(
                EVENT_ID,
                ALLOCATION_ID,
                ORDER_ID,
                ownerId,
                facilityId,
                STOCK_OPERATION_TYPE_ID,
                SOURCE_LOCATION_ID,
                DESTINATION_LOCATION_ID,
                List.of(new OrderAllocationCommittedIntegrationEvent.AssignedMove(
                        ORDER_LINE_ID,
                        MOVE_ID,
                        "SKU-1",
                        3,
                        List.of(new OrderAllocationCommittedIntegrationEvent.BatchPick(STOCK_QUANT_ID, null, 3)))),
                dispatchBy,
                80,
                OCCURRED_AT,
                null);

        assertThat(event.getStockOperationId()).isEqualTo(ALLOCATION_ID);
        assertThat(event.getOrderId()).isEqualTo(ORDER_ID);
        assertThat(event.getMoves()).hasSize(1);
        // 舊事件的批次沒有儲位，改用事件的來源儲位。
        assertThat(event.picksByLocation())
                .containsExactly(new OrderAllocationCommittedIntegrationEvent.LocationPick(
                        ORDER_LINE_ID, MOVE_ID, "SKU-1", SOURCE_LOCATION_ID, 3, null, false));
        assertThat(event.getDispatchBy()).isEqualTo(dispatchBy);
        assertThat(event.getReleasePriority()).isEqualTo(80);
        assertThatThrownBy(() -> new OrderAllocationCommittedIntegrationEvent(
                        EVENT_ID,
                        ALLOCATION_ID,
                        ORDER_ID,
                        ownerId,
                        facilityId,
                        STOCK_OPERATION_TYPE_ID,
                        SOURCE_LOCATION_ID,
                        DESTINATION_LOCATION_ID,
                        event.getMoves(),
                        dispatchBy,
                        101,
                        OCCURRED_AT,
                        null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void keepsWireEventTypesStableAndUnique() {
        List<String> eventTypes = List.of(
                OrderPlacedIntegrationEvent.EVENT_TYPE,
                OrderCancelledIntegrationEvent.EVENT_TYPE,
                OrderAllocationCommittedIntegrationEvent.EVENT_TYPE,
                StockAvailabilityIncreasedIntegrationEvent.EVENT_TYPE,
                StockReceiptConfirmedIntegrationEvent.EVENT_TYPE,
                StockOperationLifecycleIntegrationEvent.EVENT_TYPE,
                PutbackConfirmedIntegrationEvent.EVENT_TYPE,
                UnreturnedGoodsReportedIntegrationEvent.EVENT_TYPE,
                ShipmentCancelledIntegrationEvent.EVENT_TYPE,
                OutboundCancellationRequestedIntegrationEvent.EVENT_TYPE,
                OutboundCancellationRequestResolvedIntegrationEvent.EVENT_TYPE,
                OrderingCancellationRequestedIntegrationEvent.EVENT_TYPE,
                OrderingCancellationRequestResolvedIntegrationEvent.EVENT_TYPE,
                ShipmentHandedOverIntegrationEvent.EVENT_TYPE,
                OutboundMovementsCompletedIntegrationEvent.EVENT_TYPE,
                PutawayConfirmedIntegrationEvent.EVENT_TYPE,
                OrderStockReservedIntegrationEvent.EVENT_TYPE,
                OrderStockReservationLostIntegrationEvent.EVENT_TYPE,
                ShipmentReleasedIntegrationEvent.EVENT_TYPE,
                ShipmentUnreleasedIntegrationEvent.EVENT_TYPE,
                PickShortageReportedIntegrationEvent.EVENT_TYPE,
                PickShortageWaitingIntegrationEvent.EVENT_TYPE,
                PickShortageReassignedIntegrationEvent.EVENT_TYPE);

        assertThat(eventTypes)
                .containsExactly(
                        "OrderPlacedIntegrationEvent",
                        "OrderCancelledIntegrationEvent",
                        "OrderAllocationCommittedIntegrationEvent",
                        "StockAvailabilityIncreasedIntegrationEvent",
                        "StockReceiptConfirmedIntegrationEvent",
                        "StockOperationLifecycleIntegrationEvent",
                        "PutbackConfirmedIntegrationEvent",
                        "UnreturnedGoodsReportedIntegrationEvent",
                        "ShipmentCancelledIntegrationEvent",
                        "OutboundCancellationRequestedIntegrationEvent",
                        "OutboundCancellationRequestResolvedIntegrationEvent",
                        "OrderingCancellationRequestedIntegrationEvent",
                        "OrderingCancellationRequestResolvedIntegrationEvent",
                        "ShipmentHandedOverIntegrationEvent",
                        "OutboundMovementsCompletedIntegrationEvent",
                        "PutawayConfirmedIntegrationEvent",
                        "OrderStockReservedIntegrationEvent",
                        "OrderStockReservationLostIntegrationEvent",
                        "ShipmentReleasedIntegrationEvent",
                        "ShipmentUnreleasedIntegrationEvent",
                        "PickShortageReportedIntegrationEvent",
                        "PickShortageWaitingIntegrationEvent",
                        "PickShortageReassignedIntegrationEvent");
        assertThat(eventTypes).doesNotHaveDuplicates();
        assertThat(List.of(
                        OrderPlacedIntegrationEvent.CONTRACT_VERSION,
                        OrderCancelledIntegrationEvent.CONTRACT_VERSION,
                        OrderAllocationCommittedIntegrationEvent.CONTRACT_VERSION,
                        StockAvailabilityIncreasedIntegrationEvent.CONTRACT_VERSION,
                        StockReceiptConfirmedIntegrationEvent.CONTRACT_VERSION,
                        StockOperationLifecycleIntegrationEvent.CONTRACT_VERSION,
                        PutbackConfirmedIntegrationEvent.CONTRACT_VERSION,
                        UnreturnedGoodsReportedIntegrationEvent.CONTRACT_VERSION,
                        ShipmentCancelledIntegrationEvent.CONTRACT_VERSION,
                        OutboundCancellationRequestedIntegrationEvent.CONTRACT_VERSION,
                        OutboundCancellationRequestResolvedIntegrationEvent.CONTRACT_VERSION,
                        OrderingCancellationRequestedIntegrationEvent.CONTRACT_VERSION,
                        OrderingCancellationRequestResolvedIntegrationEvent.CONTRACT_VERSION,
                        ShipmentHandedOverIntegrationEvent.CONTRACT_VERSION,
                        OutboundMovementsCompletedIntegrationEvent.CONTRACT_VERSION,
                        PutawayConfirmedIntegrationEvent.CONTRACT_VERSION,
                        OrderStockReservedIntegrationEvent.CONTRACT_VERSION,
                        OrderStockReservationLostIntegrationEvent.CONTRACT_VERSION,
                        ShipmentReleasedIntegrationEvent.CONTRACT_VERSION,
                        ShipmentUnreleasedIntegrationEvent.CONTRACT_VERSION,
                        PickShortageReportedIntegrationEvent.CONTRACT_VERSION,
                        PickShortageWaitingIntegrationEvent.CONTRACT_VERSION,
                        PickShortageReassignedIntegrationEvent.CONTRACT_VERSION))
                .containsOnly(1);
    }
}
