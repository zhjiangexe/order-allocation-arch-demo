package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.UUID;

/** @param userId 操作的人；沒有登入功能的部署為 {@code null} */
public record LoadCartonCommand(UUID facilityId, UUID loadId, String cartonNo, AccessibleOwners owners, UUID userId) {}
