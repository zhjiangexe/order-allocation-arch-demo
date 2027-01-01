package com.flowzati.archone.inventory.movement.domain.valueobject;

import com.flowzati.archone.inventory.movement.domain.enums.StockOperationRecordType;
import java.util.List;
import java.util.UUID;

/**
 * 一張庫存作業上發生過的一件事，只新增、不修改。
 *
 * @param lines 哪幾列庫存、各多少；只有 {@link StockOperationRecordType#recordsLines()} 的動作才有
 * @param userId 操作的人；系統執行的動作為 {@code null}
 */
public record StockOperationRecord(
        UUID stockOperationId, StockOperationRecordType type, List<Line> lines, UUID userId) {

    public StockOperationRecord {
        if (stockOperationId == null || type == null) {
            throw new IllegalArgumentException("Stock operation record requires an operation and a type");
        }
        lines = List.copyOf(lines);
        if (type.recordsLines() == lines.isEmpty()) {
            throw new IllegalArgumentException("Record lines do not match the record type: " + type);
        }
    }

    public record Line(UUID stockQuantId, int quantity) {}

    public static StockOperationRecord of(UUID stockOperationId, StockOperationRecordType type) {
        return new StockOperationRecord(stockOperationId, type, List.of(), null);
    }

    public static StockOperationRecord withLines(
            UUID stockOperationId, StockOperationRecordType type, List<Line> lines) {
        return new StockOperationRecord(stockOperationId, type, lines, null);
    }

    public static StockOperationRecord pickShortage(UUID stockOperationId, List<Line> lines, UUID userId) {
        return new StockOperationRecord(stockOperationId, StockOperationRecordType.PICK_SHORTAGE, lines, userId);
    }

    public static StockOperationRecord putBack(UUID stockOperationId, List<Line> lines, UUID userId) {
        return new StockOperationRecord(stockOperationId, StockOperationRecordType.PUT_BACK, lines, userId);
    }

    public static StockOperationRecord unreturned(UUID stockOperationId, List<Line> lines, UUID userId) {
        return new StockOperationRecord(stockOperationId, StockOperationRecordType.UNRETURNED, lines, userId);
    }
}
