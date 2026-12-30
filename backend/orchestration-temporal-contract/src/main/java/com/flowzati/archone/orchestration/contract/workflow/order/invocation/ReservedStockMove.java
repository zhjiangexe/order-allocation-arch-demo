package com.flowzati.archone.orchestration.contract.workflow.order.invocation;

import java.util.Objects;
import java.util.UUID;

/** 一筆已保留的搬運；還沒決定從哪個儲位拿。 */
public record ReservedStockMove(UUID orderLineId, UUID moveId, String skuCode, int quantity) {

    public ReservedStockMove {
        Objects.requireNonNull(orderLineId, "Order line ID is required");
        Objects.requireNonNull(moveId, "Move ID is required");
        if (skuCode == null || skuCode.isBlank() || quantity <= 0) {
            throw new IllegalArgumentException("Reserved movement requires SKU and positive quantity");
        }
    }
}
