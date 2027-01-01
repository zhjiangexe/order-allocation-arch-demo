package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.util.UUID;

/**
 * @param pickerId 手上有這張工作的人；沒有登入功能的部署為 {@code null}
 * @param holdingPlace 已揀的貨放在哪裡；一件都沒拿到時可以是 {@code null}
 */
public record PausePickingWorkCommand(UUID pickingWorkId, AccessibleOwners owners, UUID pickerId, String holdingPlace) {

    public PausePickingWorkCommand {
        if (pickingWorkId == null || owners == null) {
            throw new IllegalArgumentException("Pausing requires a picking work and the caller's owners");
        }
    }
}
