package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** @param userId 操作的人；沒有登入功能的部署為 {@code null} */
public record AddShipmentsToLoadCommand(
        UUID facilityId, UUID loadId, List<UUID> shipmentIds, AccessibleOwners owners, UUID userId, Instant addedAt) {}
