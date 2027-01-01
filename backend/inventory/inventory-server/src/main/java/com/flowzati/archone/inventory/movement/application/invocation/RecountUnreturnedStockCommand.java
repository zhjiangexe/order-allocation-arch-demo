package com.flowzati.archone.inventory.movement.application.invocation;

import java.time.Instant;
import java.util.UUID;

/**
 * @param reportId 倉庫那一筆回報的編號；同一筆只處理一次
 * @param userId 回報的人；沒有登入功能的部署為 {@code null}
 */
public record RecountUnreturnedStockCommand(
        UUID reportId, UUID pickTaskId, int quantity, String reason, Instant reportedAt, UUID userId) {

    public RecountUnreturnedStockCommand {
        if (reportId == null || pickTaskId == null || reportedAt == null) {
            throw new IllegalArgumentException("Report, pick task and time are required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Unreturned quantity must be positive");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("State why the goods were not returned");
        }
    }
}
