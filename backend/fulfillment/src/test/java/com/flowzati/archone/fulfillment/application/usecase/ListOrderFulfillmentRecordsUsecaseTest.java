package com.flowzati.archone.fulfillment.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.fulfillment.application.enums.CancellationRecordType;
import com.flowzati.archone.fulfillment.application.enums.OrderRecordSource;
import com.flowzati.archone.fulfillment.application.result.CancellationRecordView;
import com.flowzati.archone.fulfillment.application.result.OrderRecordEntry;
import com.flowzati.archone.fulfillment.application.store.CancellationRecordStore;
import com.flowzati.archone.inventory.api.operation.InventoryOperationQueryApi;
import com.flowzati.archone.inventory.api.operation.InventoryOperationRecordView;
import com.flowzati.archone.ordering.api.query.OrderQueryApi;
import com.flowzati.archone.ordering.api.query.OrderRecordQueryView;
import com.flowzati.archone.outbound.api.shipment.OutboundShipmentQueryApi;
import com.flowzati.archone.outbound.api.shipment.OutboundShipmentRecordView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ListOrderFulfillmentRecordsUsecaseTest {

    private static final Instant T0 = Instant.parse("2026-09-20T10:00:00Z");

    private final UUID orderId = IdGenerator.nextId();
    private final UUID userId = IdGenerator.nextId();
    private final UUID locationId = IdGenerator.nextId();
    private final OrderQueryApi orders = mock(OrderQueryApi.class);
    private final InventoryOperationQueryApi operations = mock(InventoryOperationQueryApi.class);
    private final OutboundShipmentQueryApi shipments = mock(OutboundShipmentQueryApi.class);
    private final CancellationRecordStore cancellations = mock(CancellationRecordStore.class);
    private final ListOrderFulfillmentRecordsUsecase usecase =
            new ListOrderFulfillmentRecordsUsecase(orders, operations, shipments, cancellations);

    @Test
    @DisplayName("四個模組的紀錄依時間合併，新的在前，並保留操作的人、原因與儲位")
    void mergesEveryModuleNewestFirst() {
        when(orders.findRecords(orderId))
                .thenReturn(List.of(
                        new OrderRecordQueryView("PLACED", T0, userId),
                        new OrderRecordQueryView("CANCELLED", T0.plusSeconds(50), null)));
        when(operations.findPrimaryOrderRecords(orderId))
                .thenReturn(List.of(
                        new InventoryOperationRecordView("RESERVED", T0.plusSeconds(10), null, List.of()),
                        new InventoryOperationRecordView(
                                "LOCATIONS_ASSIGNED",
                                T0.plusSeconds(30),
                                null,
                                List.of(new InventoryOperationRecordView.Line(locationId, "SKU-A", 6)))));
        when(shipments.findRecordsByOrderId(orderId))
                .thenReturn(List.of(
                        new OutboundShipmentRecordView("CREATED", T0.plusSeconds(20), null, null),
                        new OutboundShipmentRecordView("UNRELEASED", T0.plusSeconds(35), userId, "客戶要改地址")));
        when(cancellations.findByOrderId(orderId))
                .thenReturn(List.of(new CancellationRecordView(
                        CancellationRecordType.REQUESTED, T0.plusSeconds(40), userId, "customer request")));

        List<OrderRecordEntry> entries = usecase.list(orderId);

        assertThat(entries)
                .extracting(OrderRecordEntry::source, OrderRecordEntry::type)
                .containsExactly(
                        tuple(OrderRecordSource.ORDER, "CANCELLED"),
                        tuple(OrderRecordSource.CANCELLATION, "REQUESTED"),
                        tuple(OrderRecordSource.SHIPMENT, "UNRELEASED"),
                        tuple(OrderRecordSource.STOCK, "LOCATIONS_ASSIGNED"),
                        tuple(OrderRecordSource.SHIPMENT, "CREATED"),
                        tuple(OrderRecordSource.STOCK, "RESERVED"),
                        tuple(OrderRecordSource.ORDER, "PLACED"));
        assertThat(entries.get(1))
                .isEqualTo(new OrderRecordEntry(
                        OrderRecordSource.CANCELLATION,
                        "REQUESTED",
                        T0.plusSeconds(40),
                        userId,
                        "customer request",
                        List.of()));
        assertThat(entries.get(2))
                .as("收回出貨單的人與原因一併帶出")
                .isEqualTo(new OrderRecordEntry(
                        OrderRecordSource.SHIPMENT, "UNRELEASED", T0.plusSeconds(35), userId, "客戶要改地址", List.of()));
        assertThat(entries.get(3).lines()).containsExactly(new OrderRecordEntry.Line(locationId, "SKU-A", 6));
        assertThat(entries.getLast().userId()).isEqualTo(userId);
    }

    @Test
    @DisplayName("開始記錄前建立的訂單沒有紀錄，回傳空清單")
    void returnsNothingForAnOrderWithoutRecords() {
        assertThat(usecase.list(orderId)).isEmpty();
    }
}
