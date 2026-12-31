package com.flowzati.archone.logisticsdata.entrypoint.rest.response;

import com.flowzati.archone.logisticsdata.domain.valueobject.CarrierDetails;
import com.flowzati.archone.logisticsdata.domain.valueobject.CarrierRecord;
import java.time.Instant;
import java.util.UUID;

/**
 * 物流商的一筆新增或修改紀錄。
 *
 * @param before 新增時為 {@code null}
 */
public record CarrierRecordResponse(
        Instant at, UUID userId, CarrierDetails before, CarrierDetails after, String reason) {

    public static CarrierRecordResponse from(CarrierRecord carrierRecord) {
        return new CarrierRecordResponse(
                carrierRecord.at(),
                carrierRecord.userId(),
                carrierRecord.before(),
                carrierRecord.after(),
                carrierRecord.reason());
    }
}
