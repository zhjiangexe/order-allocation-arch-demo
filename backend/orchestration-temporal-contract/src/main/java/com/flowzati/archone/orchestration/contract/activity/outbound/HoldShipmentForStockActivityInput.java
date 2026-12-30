package com.flowzati.archone.orchestration.contract.activity.outbound;

import java.util.Objects;
import java.util.UUID;

/** 保留的貨已不夠，請 Outbound 停止派工並等待。 */
public record HoldShipmentForStockActivityInput(String processId, UUID stockOperationId) {

    public HoldShipmentForStockActivityInput {
        if (processId == null || processId.isBlank()) {
            throw new IllegalArgumentException("Process ID is required");
        }
        Objects.requireNonNull(stockOperationId, "Stock operation ID is required");
    }
}
