package com.flowzati.archone.fulfillment.application.usecase;

import com.flowzati.archone.fulfillment.application.invocation.RecordShipmentReleasedCommand;
import com.flowzati.archone.fulfillment.application.port.OrderFulfillmentWorkflowPort;

/** 把「出貨單已放行」交給訂單的履約流程。 */
public class RecordShipmentReleasedUsecase {

    private final OrderFulfillmentWorkflowPort orderFulfillmentWorkflowPort;

    public RecordShipmentReleasedUsecase(OrderFulfillmentWorkflowPort orderFulfillmentWorkflowPort) {
        this.orderFulfillmentWorkflowPort = orderFulfillmentWorkflowPort;
    }

    public void execute(RecordShipmentReleasedCommand command) {
        orderFulfillmentWorkflowPort.shipmentReleased(command);
    }
}
