package com.flowzati.archone.inventory.movement.application.result;

import com.flowzati.archone.inventory.movement.domain.enums.StockOperationRecordType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** @param lines 指定儲位時各儲位拿多少；其他動作為空 */
public record StockOperationRecordView(StockOperationRecordType type, Instant at, List<Line> lines) {

    public StockOperationRecordView {
        lines = List.copyOf(lines);
    }

    public record Line(UUID locationId, String skuCode, int quantity) {}
}
