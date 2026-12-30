package com.flowzati.archone.inventory.api.operation;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** @param lines 指定儲位時各儲位拿多少；其他動作為空 */
public record InventoryOperationRecordView(String type, Instant at, List<Line> lines) {

    public record Line(UUID locationId, String skuCode, int quantity) {}
}
