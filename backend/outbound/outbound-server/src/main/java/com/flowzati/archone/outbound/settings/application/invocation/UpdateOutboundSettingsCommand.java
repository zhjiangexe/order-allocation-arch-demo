package com.flowzati.archone.outbound.settings.application.invocation;

import com.flowzati.archone.outbound.settings.domain.valueobject.OutboundSettings;
import java.util.UUID;

/** @param userId 操作的人；沒有登入功能的部署為 {@code null} */
public record UpdateOutboundSettingsCommand(UUID facilityId, UUID userId, OutboundSettings settings, String reason) {}
