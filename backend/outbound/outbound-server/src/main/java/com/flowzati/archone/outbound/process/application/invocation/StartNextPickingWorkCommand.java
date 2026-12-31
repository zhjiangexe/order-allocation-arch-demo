package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.time.Instant;
import java.util.UUID;

/**
 * 領取一座倉庫佇列的下一張揀貨工作。
 *
 * @param pickerId 領取的人；沒有登入功能的部署是 {@code null}
 */
public record StartNextPickingWorkCommand(UUID facilityId, AccessibleOwners owners, UUID pickerId, Instant startedAt) {

    public StartNextPickingWorkCommand {
        if (facilityId == null || owners == null || startedAt == null) {
            throw new IllegalArgumentException("Starting to pick requires a facility, the caller's owners and a time");
        }
    }
}
