package com.flowzati.archone.orchestration.contract.activity.outbound;

import com.flowzati.archone.orchestration.contract.workflow.order.invocation.StockOperationAssignedInput;
import java.util.Objects;

/** 向 Outbound 下達倉庫出庫需求，由 Outbound 以 committed stock-operation snapshot 冪等建立 Shipment。 */
public record ReleaseToWarehouseActivityInput(String processId, StockOperationAssignedInput assignment) {

    public ReleaseToWarehouseActivityInput {
        if (processId == null || processId.isBlank()) {
            throw new IllegalArgumentException("Process ID is required");
        }
        Objects.requireNonNull(assignment, "Stock operation assignment snapshot is required");
    }
}
