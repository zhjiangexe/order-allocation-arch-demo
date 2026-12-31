package com.flowzati.archone.outbound.loading.domain.valueobject;

import java.time.Instant;
import java.util.UUID;

/**
 * 門口上發生過的一次新增或修改，只新增、不修改。
 *
 * @param before 新增時為 {@code null}
 * @param reason 修改時必填，新增時沒有
 * @param userId 操作的人；沒有登入功能的部署為 {@code null}
 */
public record DockDoorRecord(
        UUID dockDoorId, DockDoorDetails before, DockDoorDetails after, String reason, Instant at, UUID userId) {

    public DockDoorRecord {
        if (dockDoorId == null || after == null || at == null) {
            throw new IllegalArgumentException("Dock door record requires its ID, content and time");
        }
        if (before != null && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("A dock door update requires a reason");
        }
    }
}
