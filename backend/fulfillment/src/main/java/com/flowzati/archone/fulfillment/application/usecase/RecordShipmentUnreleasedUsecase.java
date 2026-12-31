package com.flowzati.archone.fulfillment.application.usecase;

import com.flowzati.archone.fulfillment.application.invocation.RecordShipmentUnreleasedCommand;
import com.flowzati.archone.fulfillment.application.port.OrderFulfillmentWorkflowPort;

/** 把「出貨單已收回」交給訂單的履約流程。 */
public class RecordShipmentUnreleasedUsecase {

    private final OrderFulfillmentWorkflowPort orderFulfillmentWorkflowPort;

    public RecordShipmentUnreleasedUsecase(OrderFulfillmentWorkflowPort orderFulfillmentWorkflowPort) {
        this.orderFulfillmentWorkflowPort = orderFulfillmentWorkflowPort;
    }

    public void execute(RecordShipmentUnreleasedCommand command) {
        orderFulfillmentWorkflowPort.shipmentUnreleased(command);
    }
}
