package com.flowzati.archone.outbound.picking.application.result;

import java.time.Instant;
import java.util.UUID;

/** Outbound 實揀任務的唯讀表示。 */
public record PickTaskView(
        UUID pickTaskId,
        UUID orderLineId,
        UUID moveId,
        String skuCode,
        UUID sourceLocationId,
        int requestedQuantity,
        int pickedQuantity,
        String status,
        Instant confirmedAt) {}
