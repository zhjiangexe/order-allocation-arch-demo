package com.flowzati.archone.fulfillment.application.result;

import com.flowzati.archone.fulfillment.application.enums.FulfillmentWorkflowQueryStatus;
import com.flowzati.archone.inventory.api.operation.InventoryOperationView;
import com.flowzati.archone.orchestration.contract.workflow.order.result.OrderFulfillmentSnapshot;
import com.flowzati.archone.ordering.api.query.OrderQueryView;
import com.flowzati.archone.outbound.api.shipment.OutboundShipmentView;
import java.util.List;

public record OrderFulfillmentQueryResult(
        OrderQueryView order,
        InventoryOperationView stockOperation,
        List<OutboundShipmentView> shipments,
        OrderFulfillmentSnapshot temporalWorkflow,
        FulfillmentWorkflowQueryStatus workflowQueryStatus) {

    public OrderFulfillmentQueryResult {
        shipments = List.copyOf(shipments);
    }
}
