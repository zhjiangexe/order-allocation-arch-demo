package com.flowzati.archone.inventory.api.operation;

import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;

public interface InventoryOperationQueryApi {

    @GetExchange("/internal/inventory/stock-operations/primary-order")
    InventoryOperationView findPrimaryOrder(@RequestParam("orderId") UUID orderId);

    /** 依發生順序。 */
    @GetExchange("/internal/inventory/stock-operations/primary-order/records")
    List<InventoryOperationRecordView> findPrimaryOrderRecords(@RequestParam("orderId") UUID orderId);
}
