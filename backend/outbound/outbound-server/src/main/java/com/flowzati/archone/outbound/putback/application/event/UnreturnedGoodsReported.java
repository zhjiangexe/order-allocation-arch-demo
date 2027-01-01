package com.flowzati.archone.outbound.putback.application.event;

import java.time.Instant;
import java.util.UUID;

/** 取消的訂單有已揀的貨找不到，或放不回儲位。 */
public record UnreturnedGoodsReported(
        UUID reportId,
        UUID shipmentId,
        UUID stockOperationId,
        UUID orderId,
        UUID pickTaskId,
        int quantity,
        String reason,
        Instant reportedAt,
        UUID reportedBy) {}
