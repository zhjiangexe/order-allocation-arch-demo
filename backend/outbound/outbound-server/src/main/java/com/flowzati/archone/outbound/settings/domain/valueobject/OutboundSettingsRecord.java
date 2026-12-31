package com.flowzati.archone.outbound.settings.domain.valueobject;

import java.time.Instant;
import java.util.UUID;

/**
 * 出貨設定的一次修改，只新增、不修改。
 *
 * @param before 第一次修改時是預設值
 * @param userId 操作的人；沒有登入功能的部署為 {@code null}
 */
public record OutboundSettingsRecord(
        UUID facilityId, OutboundSettings before, OutboundSettings after, String reason, Instant at, UUID userId) {

    public OutboundSettingsRecord {
        if (facilityId == null || before == null || after == null || at == null) {
            throw new IllegalArgumentException("Outbound settings record requires its facility, contents and time");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A settings change requires a reason");
        }
    }
}
