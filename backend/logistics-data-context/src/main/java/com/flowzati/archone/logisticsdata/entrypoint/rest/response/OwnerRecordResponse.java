package com.flowzati.archone.logisticsdata.entrypoint.rest.response;

import com.flowzati.archone.logisticsdata.domain.valueobject.OwnerDetails;
import com.flowzati.archone.logisticsdata.domain.valueobject.OwnerRecord;
import java.time.Instant;
import java.util.UUID;

/**
 * 貨主的一筆新增或修改紀錄。
 *
 * @param before 新增時為 {@code null}
 */
public record OwnerRecordResponse(Instant at, UUID userId, OwnerDetails before, OwnerDetails after, String reason) {

    public static OwnerRecordResponse from(OwnerRecord ownerRecord) {
        return new OwnerRecordResponse(
                ownerRecord.at(),
                ownerRecord.userId(),
                ownerRecord.before(),
                ownerRecord.after(),
                ownerRecord.reason());
    }
}
