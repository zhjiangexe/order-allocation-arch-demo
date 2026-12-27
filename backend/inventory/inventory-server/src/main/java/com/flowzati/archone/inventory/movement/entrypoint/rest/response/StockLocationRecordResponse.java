package com.flowzati.archone.inventory.movement.entrypoint.rest.response;

import com.flowzati.archone.inventory.location.domain.valueobject.CodeAndName;
import com.flowzati.archone.inventory.location.domain.valueobject.StockLocationRecord;
import java.time.Instant;
import java.util.UUID;

/**
 * 儲位的一筆新增或修改紀錄。
 *
 * @param before 新增時為 {@code null}
 */
public record StockLocationRecordResponse(
        Instant at, UUID userId, CodeAndName before, CodeAndName after, String reason) {

    public static StockLocationRecordResponse from(StockLocationRecord stockLocationRecord) {
        return new StockLocationRecordResponse(
                stockLocationRecord.at(),
                stockLocationRecord.userId(),
                stockLocationRecord.before(),
                stockLocationRecord.after(),
                stockLocationRecord.reason());
    }
}
