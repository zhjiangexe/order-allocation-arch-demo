package com.flowzati.archone.outbound.loading.application.invocation;

import com.flowzati.archone.outbound.loading.domain.valueobject.OutboundLoadDetails;
import java.time.Instant;
import java.util.UUID;

/** @param userId 操作的人；沒有登入功能的部署為 {@code null} */
public record ChangeOutboundLoadCommand(
        UUID facilityId, UUID loadId, OutboundLoadDetails details, String reason, UUID userId, Instant changedAt) {}
