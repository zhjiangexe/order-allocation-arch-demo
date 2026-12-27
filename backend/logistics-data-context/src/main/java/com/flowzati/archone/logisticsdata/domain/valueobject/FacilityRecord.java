package com.flowzati.archone.logisticsdata.domain.valueobject;

import java.time.Instant;
import java.util.UUID;

/**
 * 倉庫上發生過的一次新增或修改，只新增、不修改。
 *
 * @param before 新增時為 {@code null}
 * @param reason 修改時必填，新增時沒有
 * @param userId 操作的人；沒有登入功能的部署為 {@code null}
 */
public record FacilityRecord(
        UUID facilityId, CodeAndName before, CodeAndName after, String reason, Instant at, UUID userId) {

    public FacilityRecord {
        if (facilityId == null || after == null || at == null) {
            throw new IllegalArgumentException("Facility record requires its ID, content and time");
        }
        if (before != null && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("A facility update requires a reason");
        }
    }
}
