package com.flowzati.archone.fulfillment.application.invocation;

import java.time.Instant;
import java.util.UUID;

/**
 * 跨重試保持不變的取消命令內容。
 *
 * @param userId 申請的人；沒有登入功能的部署為 {@code null}
 */
public record FulfillmentCancellationCommand(
        UUID requestId, UUID orderId, Instant requestedAt, String reason, UUID userId) {

    public FulfillmentCancellationCommand {
        if (requestId == null || orderId == null || requestedAt == null) {
            throw new IllegalArgumentException("Cancellation request ID, Order ID and requested time are required");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Cancellation reason is required");
        }
        if (reason.length() > 512) {
            throw new IllegalArgumentException("Cancellation reason must not exceed 512 characters");
        }
    }
}
