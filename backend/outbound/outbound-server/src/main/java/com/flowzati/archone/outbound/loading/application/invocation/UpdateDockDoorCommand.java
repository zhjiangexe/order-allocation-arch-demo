package com.flowzati.archone.outbound.loading.application.invocation;

import com.flowzati.archone.outbound.loading.domain.valueobject.DockDoorDetails;
import java.util.UUID;

/** @param userId 操作的人；沒有登入功能的部署為 {@code null} */
public record UpdateDockDoorCommand(
        UUID facilityId, UUID dockDoorId, UUID userId, DockDoorDetails details, String reason) {}
