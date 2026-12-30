package com.flowzati.archone.fulfillment.application.usecase;

import com.flowzati.archone.fulfillment.application.port.FulfillmentWorkflowStateReader;
import com.flowzati.archone.fulfillment.application.result.FulfillmentWorkflowQueryResult;
import com.flowzati.archone.fulfillment.application.result.OrderFulfillmentQueryResult;
import com.flowzati.archone.inventory.api.operation.InventoryOperationQueryApi;
import com.flowzati.archone.inventory.api.operation.InventoryOperationView;
import com.flowzati.archone.ordering.api.query.OrderQueryApi;
import com.flowzati.archone.outbound.api.shipment.OutboundShipmentQueryApi;
import com.flowzati.archone.outbound.api.shipment.OutboundShipmentView;
import java.util.List;
import java.util.UUID;

/** Monolith composition query；只組合各 Context 公開的 application query，不直接查它們的資料表。 */
public class GetOrderFulfillmentUsecase {

    private final OrderQueryApi orderQueryApi;
    private final InventoryOperationQueryApi inventoryOperationQueryApi;
    private final OutboundShipmentQueryApi outboundShipmentQueryApi;
    private final FulfillmentWorkflowStateReader workflowStateReader;

    public GetOrderFulfillmentUsecase(
            OrderQueryApi orderQueryApi,
            InventoryOperationQueryApi inventoryOperationQueryApi,
            OutboundShipmentQueryApi outboundShipmentQueryApi,
            FulfillmentWorkflowStateReader workflowStateReader) {
        this.orderQueryApi = orderQueryApi;
        this.inventoryOperationQueryApi = inventoryOperationQueryApi;
        this.outboundShipmentQueryApi = outboundShipmentQueryApi;
        this.workflowStateReader = workflowStateReader;
    }

    public OrderFulfillmentQueryResult query(UUID orderId) {
        var order = orderQueryApi.get(orderId);
        InventoryOperationView stockOperation = inventoryOperationQueryApi.findPrimaryOrder(orderId);
        List<OutboundShipmentView> shipments = outboundShipmentQueryApi.findByOrderId(orderId);
        FulfillmentWorkflowQueryResult workflowQuery = workflowStateReader.find(orderId);
        return new OrderFulfillmentQueryResult(
                order, stockOperation, shipments, workflowQuery.snapshot(), workflowQuery.status());
    }
}
