package com.flowzati.archone.inventory.movement.application.result;

import com.flowzati.archone.inventory.movement.domain.enums.StockOperationRecordType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * @param userId 操作的人；系統執行的動作為 {@code null}
 * @param lines 每個儲位各多少；只有保留數量或拿掉儲位這類動作為空
 */
public record StockOperationRecordView(StockOperationRecordType type, Instant at, UUID userId, List<Line> lines) {

    public StockOperationRecordView {
        lines = List.copyOf(lines);
    }

    public record Line(UUID locationId, String skuCode, int quantity) {}
}
