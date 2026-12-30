package com.flowzati.archone.fulfillment.application.usecase;

import com.flowzati.archone.fulfillment.application.invocation.RecordStockReservedCommand;
import com.flowzati.archone.fulfillment.application.port.OrderFulfillmentWorkflowPort;

/** 把「庫存已保留」交給訂單的履約流程。 */
public class RecordStockReservedUsecase {

    private final OrderFulfillmentWorkflowPort orderFulfillmentWorkflowPort;

    public RecordStockReservedUsecase(OrderFulfillmentWorkflowPort orderFulfillmentWorkflowPort) {
        this.orderFulfillmentWorkflowPort = orderFulfillmentWorkflowPort;
    }

    public void execute(RecordStockReservedCommand command) {
        orderFulfillmentWorkflowPort.stockReserved(command);
    }
}
