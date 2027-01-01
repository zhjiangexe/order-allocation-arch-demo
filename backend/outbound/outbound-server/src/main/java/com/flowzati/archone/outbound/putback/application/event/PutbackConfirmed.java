package com.flowzati.archone.outbound.putback.application.event;

import java.time.Instant;
import java.util.UUID;

/** 取消的訂單有一部分已揀的貨放回儲位。 */
public record PutbackConfirmed(
        UUID putbackId,
        UUID shipmentId,
        UUID stockOperationId,
        UUID orderId,
        UUID pickTaskId,
        UUID locationId,
        int quantity,
        Instant putBackAt,
        UUID putBackBy) {}
