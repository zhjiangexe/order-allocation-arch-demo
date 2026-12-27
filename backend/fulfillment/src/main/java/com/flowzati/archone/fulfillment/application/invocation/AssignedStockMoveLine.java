package com.flowzati.archone.fulfillment.application.invocation;

import java.util.UUID;

/** {@link RecordStockOperationAssignedCommand} 的一行：已配貨的 move 在一個儲位要取走的數量。 */
public record AssignedStockMoveLine(
        UUID orderLineId, UUID moveId, String skuCode, UUID sourceLocationId, int quantity) {}
