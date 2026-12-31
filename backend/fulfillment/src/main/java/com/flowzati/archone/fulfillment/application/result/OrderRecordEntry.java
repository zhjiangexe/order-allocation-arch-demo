package com.flowzati.archone.fulfillment.application.result;

import com.flowzati.archone.fulfillment.application.enums.OrderRecordSource;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 訂單操作紀錄中的一筆。
 *
 * @param type 各模組自己的動作名稱，與 {@code source} 合起來才能分辨
 * @param userId 操作的人；系統自動執行時為 {@code null}
 * @param reason 申請取消、收回出貨單或調到最前面的原因；其他動作為 {@code null}
 * @param lines 指定儲位時各儲位拿多少；其他動作為空
 */
public record OrderRecordEntry(
        OrderRecordSource source, String type, Instant at, UUID userId, String reason, List<Line> lines) {

    public record Line(UUID locationId, String skuCode, int quantity) {}
}
