package com.flowzati.archone.logisticsdata.entrypoint.rest.response;

import com.flowzati.archone.logisticsdata.domain.valueobject.CodeAndName;
import com.flowzati.archone.logisticsdata.domain.valueobject.FacilityRecord;
import java.time.Instant;
import java.util.UUID;

/**
 * 倉庫的一筆新增或修改紀錄。
 *
 * @param before 新增時為 {@code null}
 */
public record FacilityRecordResponse(Instant at, UUID userId, CodeAndName before, CodeAndName after, String reason) {

    public static FacilityRecordResponse from(FacilityRecord facilityRecord) {
        return new FacilityRecordResponse(
                facilityRecord.at(),
                facilityRecord.userId(),
                facilityRecord.before(),
                facilityRecord.after(),
                facilityRecord.reason());
    }
}
