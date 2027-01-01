package com.flowzati.archone.inventory.movement.application.invocation;

import java.time.Instant;
import java.util.UUID;

/**
 * @param locationId 實際放回的儲位，可能不是原本拿貨的那一格
 * @param userId 放回的人；系統模擬或沒有登入功能的部署為 {@code null}
 */
public record PutBackStockCommand(
        UUID putbackId, UUID pickTaskId, UUID locationId, int quantity, Instant putBackAt, UUID userId) {

    public PutBackStockCommand {
        if (putbackId == null || pickTaskId == null || locationId == null || putBackAt == null) {
            throw new IllegalArgumentException("Putback, pick task, location and time are required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Putback quantity must be positive");
        }
    }
}
