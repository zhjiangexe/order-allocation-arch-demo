package com.flowzati.archone.fulfillment.application.usecase;

import com.flowzati.archone.fulfillment.application.enums.OrderRecordSource;
import com.flowzati.archone.fulfillment.application.result.OrderRecordEntry;
import com.flowzati.archone.fulfillment.application.store.CancellationRecordStore;
import com.flowzati.archone.inventory.api.operation.InventoryOperationQueryApi;
import com.flowzati.archone.ordering.api.query.OrderQueryApi;
import com.flowzati.archone.outbound.api.shipment.OutboundShipmentQueryApi;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** 把各模組記下的操作紀錄合併成訂單的一份，由新到舊。 */
@Service
public class ListOrderFulfillmentRecordsUsecase {

    private final OrderQueryApi orderQueryApi;
    private final InventoryOperationQueryApi inventoryOperationQueryApi;
    private final OutboundShipmentQueryApi outboundShipmentQueryApi;
    private final CancellationRecordStore cancellationRecordStore;

    public ListOrderFulfillmentRecordsUsecase(
            OrderQueryApi orderQueryApi,
            InventoryOperationQueryApi inventoryOperationQueryApi,
            OutboundShipmentQueryApi outboundShipmentQueryApi,
            CancellationRecordStore cancellationRecordStore) {
        this.orderQueryApi = orderQueryApi;
        this.inventoryOperationQueryApi = inventoryOperationQueryApi;
        this.outboundShipmentQueryApi = outboundShipmentQueryApi;
        this.cancellationRecordStore = cancellationRecordStore;
    }

    public List<OrderRecordEntry> list(UUID orderId) {
        List<OrderRecordEntry> entries = new ArrayList<>();
        orderQueryApi
                .findRecords(orderId)
                .forEach(entry -> entries.add(new OrderRecordEntry(
                        OrderRecordSource.ORDER, entry.type(), entry.at(), entry.userId(), null, List.of())));
        cancellationRecordStore
                .findByOrderId(orderId)
                .forEach(entry -> entries.add(new OrderRecordEntry(
                        OrderRecordSource.CANCELLATION,
                        entry.type().name(),
                        entry.at(),
                        entry.userId(),
                        entry.reason(),
                        List.of())));
        inventoryOperationQueryApi
                .findPrimaryOrderRecords(orderId)
                .forEach(entry -> entries.add(new OrderRecordEntry(
                        OrderRecordSource.STOCK,
                        entry.type(),
                        entry.at(),
                        entry.userId(),
                        null,
                        entry.lines().stream()
                                .map(line ->
                                        new OrderRecordEntry.Line(line.locationId(), line.skuCode(), line.quantity()))
                                .toList())));
        outboundShipmentQueryApi
                .findRecordsByOrderId(orderId)
                .forEach(entry -> entries.add(new OrderRecordEntry(
                        OrderRecordSource.SHIPMENT,
                        entry.type(),
                        entry.at(),
                        entry.userId(),
                        entry.reason(),
                        List.of())));
        entries.sort(Comparator.comparing(OrderRecordEntry::at));
        return entries.reversed();
    }
}
