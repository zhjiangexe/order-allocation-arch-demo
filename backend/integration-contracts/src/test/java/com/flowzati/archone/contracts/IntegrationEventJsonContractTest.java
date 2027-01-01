package com.flowzati.archone.contracts;

import static org.assertj.core.api.Assertions.assertThat;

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
import com.flowzati.archone.contracts.ordering.v1.OrderingEventDestinations;
import com.flowzati.archone.contracts.outbound.v1.OutboundCancellationRequestResolvedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.PickShortageReportedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.PutbackConfirmedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentCancelledIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentHandedOverIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentReleasedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.ShipmentUnreleasedIntegrationEvent;
import com.flowzati.archone.contracts.outbound.v1.UnreturnedGoodsReportedIntegrationEvent;
import com.flowzati.archone.messaging.events.IntegrationEvent;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.DateTimeFeature;

class IntegrationEventJsonContractTest {

    private static final UUID EVENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID ORDER_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID OWNER_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID FACILITY_ID = UUID.fromString("00000000-0000-0000-0000-000000000004");
    private static final UUID LOCATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000005");
    private static final UUID ALLOCATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000006");
    private static final UUID ORDER_LINE_ID = UUID.fromString("00000000-0000-0000-0000-000000000007");
    private static final UUID MOVE_ID = UUID.fromString("00000000-0000-0000-0000-000000000008");
    private static final UUID SHIPMENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000009");
    private static final UUID WAVE_ID = UUID.fromString("00000000-0000-0000-0000-00000000000e");
    private static final UUID CANCELLATION_REQUEST_ID = UUID.fromString("00000000-0000-0000-0000-000000000010");
    private static final UUID STOCK_QUANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000014");
    private static final UUID PICKING_TYPE_ID = UUID.fromString("00000000-0000-0000-0000-000000000015");
    private static final UUID DESTINATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000016");
    private static final UUID PICK_TASK_ID = UUID.fromString("00000000-0000-0000-0000-000000000017");
    private static final UUID PUTBACK_ID = UUID.fromString("00000000-0000-0000-0000-000000000018");
    private static final UUID PUT_BACK_BY = UUID.fromString("00000000-0000-0000-0000-000000000019");
    private static final UUID PICKER_ID = UUID.fromString("00000000-0000-0000-0000-000000000020");
    private static final Instant OCCURRED_AT = Instant.parse("2026-08-07T00:00:00Z");

    private final ObjectMapper objectMapper = new ObjectMapper()
            .rebuild()
            .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    @Test
    void orderPlacedAsyncApiDemoMatchesTheJavaAndGoldenJsonContract() throws Exception {
        try (InputStream document = getClass().getResourceAsStream("/asyncapi/order-placed-v1.json");
                InputStream golden = getClass().getResourceAsStream("/contracts/order-placed-v1.json")) {
            assertThat(document).isNotNull();
            assertThat(golden).isNotNull();
            var asyncApi = objectMapper.readTree(document);
            var payload = asyncApi.get("components").get("messages").get("orderPlaced");
            var schema = payload.get("payload");

            assertThat(asyncApi.get("asyncapi").asText()).isEqualTo("3.1.0");
            assertThat(asyncApi.get("channels")
                            .get("orderEvents")
                            .get("address")
                            .asText())
                    .isEqualTo(OrderingEventDestinations.ORDER_EVENTS);
            assertThat(payload.get("name").asText()).isEqualTo(OrderPlacedIntegrationEvent.EVENT_TYPE);
            assertThat(schema.get("required").toString()).isEqualTo("[\"eventId\",\"orderId\",\"receivedAt\"]");
            assertThat(payload.get("examples").get(0).get("payload")).isEqualTo(objectMapper.readTree(golden));
        }
    }

    @Test
    void readsAnAssignmentPublishedBeforePicksCarriedExpiryDates() throws Exception {
        try (InputStream golden = getClass().getResourceAsStream("/contracts/order-allocation-committed-v1.json")) {
            var payload = (tools.jackson.databind.node.ObjectNode) objectMapper.readTree(golden);
            var batchPick = (tools.jackson.databind.node.ObjectNode)
                    payload.get("moves").get(0).get("batchPicks").get(0);
            batchPick.remove("expiryDate");
            batchPick.remove("mixedExpiry");

            var event = objectMapper.readValue(payload.toString(), OrderAllocationCommittedIntegrationEvent.class);

            var pick = event.getMoves().get(0).batchPicks().get(0);
            assertThat(pick.expiryDate()).isNull();
            assertThat(pick.mixedExpiry()).isFalse();
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("contracts")
    void matchesGoldenPayloadAndRoundTrips(
            String resource, IntegrationEvent event, Class<? extends IntegrationEvent> eventClass) throws Exception {
        try (InputStream expectedJson = getClass().getResourceAsStream("/contracts/" + resource)) {
            assertThat(expectedJson).as("golden contract %s", resource).isNotNull();
            var goldenPayload = objectMapper.readTree(expectedJson);
            assertThat(objectMapper.readTree(objectMapper.writeValueAsString(event)))
                    .isEqualTo(goldenPayload);

            IntegrationEvent restoredGolden = objectMapper.readValue(goldenPayload.toString(), eventClass);
            assertThat(objectMapper.readTree(objectMapper.writeValueAsString(restoredGolden)))
                    .isEqualTo(goldenPayload);
            assertThat(restoredGolden.eventType()).isEqualTo(event.eventType());
        }

        IntegrationEvent restored = objectMapper.readValue(objectMapper.writeValueAsString(event), eventClass);
        assertThat(restored.getEventId()).isEqualTo(event.getEventId());
        assertThat(restored.eventType()).isEqualTo(event.eventType());
    }

    private static Stream<Arguments> contracts() {
        return Stream.of(
                Arguments.of(
                        "order-placed-v1.json",
                        new OrderPlacedIntegrationEvent(EVENT_ID, ORDER_ID, OCCURRED_AT),
                        OrderPlacedIntegrationEvent.class),
                Arguments.of(
                        "order-cancelled-v1.json",
                        new OrderCancelledIntegrationEvent(EVENT_ID, ORDER_ID, OCCURRED_AT),
                        OrderCancelledIntegrationEvent.class),
                Arguments.of(
                        "stock-availability-increased-v1.json",
                        new StockAvailabilityIncreasedIntegrationEvent(
                                EVENT_ID, OWNER_ID, FACILITY_ID, LOCATION_ID, "SKU-1", 3),
                        StockAvailabilityIncreasedIntegrationEvent.class),
                Arguments.of(
                        "stock-receipt-confirmed-v1.json",
                        new StockReceiptConfirmedIntegrationEvent(
                                EVENT_ID, new UUID(0, 16), OWNER_ID, FACILITY_ID, LOCATION_ID, "SKU-1", 3),
                        StockReceiptConfirmedIntegrationEvent.class),
                Arguments.of(
                        "putaway-confirmed-v1.json",
                        new PutawayConfirmedIntegrationEvent(
                                EVENT_ID,
                                new UUID(0, 16),
                                new UUID(0, 17),
                                OWNER_ID,
                                FACILITY_ID,
                                LOCATION_ID,
                                "SKU-1",
                                LocalDate.of(2026, 12, 26),
                                LocalDate.of(2027, 12, 26),
                                60,
                                new UUID(0, 18)),
                        PutawayConfirmedIntegrationEvent.class),
                Arguments.of(
                        "stock-operation-lifecycle-v1.json",
                        new StockOperationLifecycleIntegrationEvent(
                                EVENT_ID,
                                ALLOCATION_ID,
                                PICKING_TYPE_ID,
                                "ORDER",
                                ORDER_ID.toString(),
                                "PRIMARY",
                                StockOperationLifecycleIntegrationEvent.LifecycleAction.RELEASED,
                                java.util.List.of(new StockOperationLifecycleIntegrationEvent.MoveSnapshot(
                                        MOVE_ID,
                                        ORDER_LINE_ID.toString(),
                                        "SKU-1",
                                        3,
                                        java.util.List.of(new StockOperationLifecycleIntegrationEvent.BatchSnapshot(
                                                STOCK_QUANT_ID, 3)))),
                                OCCURRED_AT),
                        StockOperationLifecycleIntegrationEvent.class),
                Arguments.of(
                        "order-allocation-committed-v1.json",
                        new OrderAllocationCommittedIntegrationEvent(
                                EVENT_ID,
                                ALLOCATION_ID,
                                ORDER_ID,
                                OWNER_ID,
                                FACILITY_ID,
                                PICKING_TYPE_ID,
                                LOCATION_ID,
                                DESTINATION_ID,
                                java.util.List.of(new OrderAllocationCommittedIntegrationEvent.AssignedMove(
                                        ORDER_LINE_ID,
                                        MOVE_ID,
                                        "SKU-1",
                                        3,
                                        java.util.List.of(new OrderAllocationCommittedIntegrationEvent.BatchPick(
                                                STOCK_QUANT_ID,
                                                LOCATION_ID,
                                                3,
                                                java.time.LocalDate.of(2027, 3, 1),
                                                true)))),
                                OCCURRED_AT.plusSeconds(3600),
                                80,
                                OCCURRED_AT,
                                WAVE_ID),
                        OrderAllocationCommittedIntegrationEvent.class),
                Arguments.of(
                        "order-stock-reserved-v1.json",
                        new OrderStockReservedIntegrationEvent(
                                EVENT_ID,
                                ALLOCATION_ID,
                                ORDER_ID,
                                OWNER_ID,
                                FACILITY_ID,
                                java.util.List.of(new OrderStockReservedIntegrationEvent.ReservedMove(
                                        ORDER_LINE_ID, MOVE_ID, "SKU-1", 3)),
                                OCCURRED_AT.plusSeconds(3600),
                                80,
                                OCCURRED_AT),
                        OrderStockReservedIntegrationEvent.class),
                Arguments.of(
                        "order-stock-reservation-lost-v1.json",
                        new OrderStockReservationLostIntegrationEvent(EVENT_ID, ALLOCATION_ID, ORDER_ID, OCCURRED_AT),
                        OrderStockReservationLostIntegrationEvent.class),
                Arguments.of(
                        "shipment-released-v1.json",
                        new ShipmentReleasedIntegrationEvent(
                                EVENT_ID, SHIPMENT_ID, ALLOCATION_ID, ORDER_ID, WAVE_ID, OCCURRED_AT),
                        ShipmentReleasedIntegrationEvent.class),
                Arguments.of(
                        "shipment-unreleased-v1.json",
                        new ShipmentUnreleasedIntegrationEvent(
                                EVENT_ID, SHIPMENT_ID, ALLOCATION_ID, ORDER_ID, WAVE_ID, OCCURRED_AT),
                        ShipmentUnreleasedIntegrationEvent.class),
                Arguments.of(
                        "shipment-cancelled-v1.json",
                        new ShipmentCancelledIntegrationEvent(
                                EVENT_ID,
                                SHIPMENT_ID,
                                ALLOCATION_ID,
                                ORDER_ID,
                                CANCELLATION_REQUEST_ID,
                                OCCURRED_AT,
                                "customer request",
                                OCCURRED_AT.plusSeconds(30),
                                List.of(new ShipmentCancelledIntegrationEvent.PickedGoods(
                                        PICK_TASK_ID, MOVE_ID, LOCATION_ID, LocalDate.parse("2027-01-31"), 2))),
                        ShipmentCancelledIntegrationEvent.class),
                Arguments.of(
                        "putback-confirmed-v1.json",
                        new PutbackConfirmedIntegrationEvent(
                                EVENT_ID,
                                PUTBACK_ID,
                                SHIPMENT_ID,
                                ALLOCATION_ID,
                                ORDER_ID,
                                PICK_TASK_ID,
                                LOCATION_ID,
                                2,
                                OCCURRED_AT,
                                PUT_BACK_BY),
                        PutbackConfirmedIntegrationEvent.class),
                Arguments.of(
                        "unreturned-goods-reported-v1.json",
                        new UnreturnedGoodsReportedIntegrationEvent(
                                EVENT_ID,
                                PUTBACK_ID,
                                SHIPMENT_ID,
                                ALLOCATION_ID,
                                ORDER_ID,
                                PICK_TASK_ID,
                                2,
                                "broken on the way back",
                                OCCURRED_AT,
                                PUT_BACK_BY),
                        UnreturnedGoodsReportedIntegrationEvent.class),
                Arguments.of(
                        "pick-shortage-reported-v1.json",
                        new PickShortageReportedIntegrationEvent(
                                EVENT_ID,
                                PICK_TASK_ID,
                                SHIPMENT_ID,
                                ALLOCATION_ID,
                                ORDER_ID,
                                MOVE_ID,
                                LOCATION_ID,
                                LocalDate.parse("2027-01-31"),
                                2,
                                PickShortageReportedIntegrationEvent.Reason.NOT_FOUND,
                                OCCURRED_AT,
                                PICKER_ID),
                        PickShortageReportedIntegrationEvent.class),
                Arguments.of(
                        "pick-shortage-waiting-v1.json",
                        new PickShortageWaitingIntegrationEvent(
                                EVENT_ID, PICK_TASK_ID, ALLOCATION_ID, ORDER_ID, OCCURRED_AT),
                        PickShortageWaitingIntegrationEvent.class),
                Arguments.of(
                        "pick-shortage-reassigned-v1.json",
                        new PickShortageReassignedIntegrationEvent(
                                EVENT_ID,
                                PICK_TASK_ID,
                                ALLOCATION_ID,
                                ORDER_ID,
                                List.of(new PickShortageReassignedIntegrationEvent.Pick(
                                        LOCATION_ID, 2, LocalDate.parse("2027-01-31"), true)),
                                OCCURRED_AT),
                        PickShortageReassignedIntegrationEvent.class),
                Arguments.of(
                        "outbound-cancellation-requested-v1.json",
                        new OutboundCancellationRequestedIntegrationEvent(
                                EVENT_ID, CANCELLATION_REQUEST_ID, ORDER_ID, OCCURRED_AT, "customer request"),
                        OutboundCancellationRequestedIntegrationEvent.class),
                Arguments.of(
                        "outbound-cancellation-request-resolved-v1.json",
                        new OutboundCancellationRequestResolvedIntegrationEvent(
                                EVENT_ID,
                                CANCELLATION_REQUEST_ID,
                                ORDER_ID,
                                OCCURRED_AT,
                                "customer request",
                                OutboundCancellationRequestResolvedIntegrationEvent.Outcome.NO_SHIPMENT),
                        OutboundCancellationRequestResolvedIntegrationEvent.class),
                Arguments.of(
                        "ordering-cancellation-requested-v1.json",
                        new OrderingCancellationRequestedIntegrationEvent(
                                EVENT_ID, CANCELLATION_REQUEST_ID, ORDER_ID, OCCURRED_AT, "customer request"),
                        OrderingCancellationRequestedIntegrationEvent.class),
                Arguments.of(
                        "ordering-cancellation-request-resolved-v1.json",
                        new OrderingCancellationRequestResolvedIntegrationEvent(
                                EVENT_ID,
                                CANCELLATION_REQUEST_ID,
                                ORDER_ID,
                                OrderingCancellationRequestResolvedIntegrationEvent.Outcome.CANCELLED),
                        OrderingCancellationRequestResolvedIntegrationEvent.class),
                Arguments.of(
                        "shipment-handed-over-v1.json",
                        new ShipmentHandedOverIntegrationEvent(
                                EVENT_ID,
                                SHIPMENT_ID,
                                ALLOCATION_ID,
                                ORDER_ID,
                                java.util.List.of(MOVE_ID),
                                OCCURRED_AT),
                        ShipmentHandedOverIntegrationEvent.class),
                Arguments.of(
                        "outbound-movements-completed-v1.json",
                        new OutboundMovementsCompletedIntegrationEvent(
                                EVENT_ID,
                                ALLOCATION_ID,
                                ORDER_ID,
                                SHIPMENT_ID,
                                java.util.List.of(MOVE_ID),
                                OCCURRED_AT),
                        OutboundMovementsCompletedIntegrationEvent.class));
    }
}
