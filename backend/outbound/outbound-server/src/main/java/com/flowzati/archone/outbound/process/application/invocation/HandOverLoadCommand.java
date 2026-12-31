package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.time.Instant;
import java.util.UUID;

/**
 * @param receiverName 簽收的司機或取貨人；物流商的車可以是 {@code null}
 * @param userId 操作的人；沒有登入功能的部署為 {@code null}
 */
public record HandOverLoadCommand(
        UUID facilityId,
        UUID loadId,
        String receiverName,
        AccessibleOwners owners,
        UUID userId,
        Instant handedOverAt) {}
