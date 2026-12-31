package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.UUID;

/**
 * 接手別人還沒揀完的工作。
 *
 * @param pickerId 接手的人；沒有登入功能的部署是 {@code null}
 */
public record TakeOverPickingWorkCommand(UUID pickingWorkId, AccessibleOwners owners, UUID pickerId, String reason) {

    public TakeOverPickingWorkCommand {
        if (pickingWorkId == null || owners == null) {
            throw new IllegalArgumentException("Taking over requires a picking work and the caller's owners");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required to take over a picking work");
        }
    }
}
