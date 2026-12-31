package com.flowzati.archone.outbound.process.application.invocation;

import java.time.Instant;
import java.util.UUID;

/** @param userId 操作的人；沒有登入功能的部署為 {@code null} */
public record CancelLoadCommand(UUID facilityId, UUID loadId, String reason, UUID userId, Instant cancelledAt) {}
