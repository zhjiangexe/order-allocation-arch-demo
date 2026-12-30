package com.flowzati.archone.fulfillment.application.invocation;

import java.util.UUID;

/** {@link RecordStockReservedCommand} 的一行：一筆已保留的 move。 */
public record ReservedStockMoveLine(UUID orderLineId, UUID moveId, String skuCode, int quantity) {}
