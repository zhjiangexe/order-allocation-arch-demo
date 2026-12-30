package com.flowzati.archone.inventory.movement.domain.valueobject;

import com.flowzati.archone.inventory.movement.domain.enums.StockOperationRecordType;
import java.util.List;
import java.util.UUID;

/**
 * 一張庫存作業上發生過的一件事，只新增、不修改。
 *
 * @param lines 指定儲位時從哪幾列庫存各拿多少；其他動作都是整張單，為空
 */
public record StockOperationRecord(UUID stockOperationId, StockOperationRecordType type, List<Line> lines) {

    public StockOperationRecord {
        if (stockOperationId == null || type == null) {
            throw new IllegalArgumentException("Stock operation record requires an operation and a type");
        }
        lines = List.copyOf(lines);
        if ((type == StockOperationRecordType.LOCATIONS_ASSIGNED) == lines.isEmpty()) {
            throw new IllegalArgumentException("Only a location assignment records lines, and it must have some");
        }
    }

    public record Line(UUID stockQuantId, int quantity) {}

    public static StockOperationRecord of(UUID stockOperationId, StockOperationRecordType type) {
        return new StockOperationRecord(stockOperationId, type, List.of());
    }

    public static StockOperationRecord locationsAssigned(UUID stockOperationId, List<Line> lines) {
        return new StockOperationRecord(stockOperationId, StockOperationRecordType.LOCATIONS_ASSIGNED, lines);
    }
}
