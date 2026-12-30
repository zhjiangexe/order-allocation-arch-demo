package com.flowzati.archone.orchestration.contract.activity.outbound;

import com.flowzati.archone.orchestration.contract.workflow.order.invocation.StockReservedInput;
import java.util.Objects;

/** 向 Outbound 下達倉庫出庫需求，由 Outbound 以 庫存保留內容 冪等建立 Shipment。 */
public record ReleaseToWarehouseActivityInput(String processId, StockReservedInput reservation) {

    public ReleaseToWarehouseActivityInput {
        if (processId == null || processId.isBlank()) {
            throw new IllegalArgumentException("Process ID is required");
        }
        Objects.requireNonNull(reservation, "Stock reservation is required");
    }
}
