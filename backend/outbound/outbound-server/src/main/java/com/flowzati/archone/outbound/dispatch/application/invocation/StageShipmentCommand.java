package com.flowzati.archone.outbound.dispatch.application.invocation;

import java.time.Instant;
import java.util.UUID;

/** @param stagedBy 把最後一箱放到門口的人；系統做的為 {@code null} */
public record StageShipmentCommand(UUID shipmentId, Instant stagedAt, UUID stagedBy) {}
