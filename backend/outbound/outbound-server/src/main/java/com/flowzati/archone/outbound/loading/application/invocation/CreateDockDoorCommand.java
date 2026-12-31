package com.flowzati.archone.outbound.loading.application.invocation;

import java.util.UUID;

/** @param userId 操作的人；沒有登入功能的部署為 {@code null} */
public record CreateDockDoorCommand(UUID facilityId, UUID userId, String code, String name) {}
