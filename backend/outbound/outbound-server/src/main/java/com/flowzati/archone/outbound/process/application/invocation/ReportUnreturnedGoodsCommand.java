package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.time.Instant;
import java.util.UUID;

/** @param reportId 由畫面產生；重送時認得出是同一筆 */
public record ReportUnreturnedGoodsCommand(
        UUID putbackWorkId,
        AccessibleOwners owners,
        UUID userId,
        UUID reportId,
        UUID pickTaskId,
        int quantity,
        String reason,
        Instant reportedAt) {}
