package com.flowzati.archone.outbound.picking.application.invocation;

import java.time.Instant;
import java.util.UUID;

/**
 * 開始揀一張工作。
 *
 * @param pickerId 開始的人；系統或沒有登入功能的部署為 {@code null}
 */
public record StartPickingWorkCommand(UUID pickingWorkId, UUID pickerId, Instant startedAt) {

    public StartPickingWorkCommand {
        if (pickingWorkId == null || startedAt == null) {
            throw new IllegalArgumentException("Starting to pick requires a picking work and a time");
        }
    }
}
