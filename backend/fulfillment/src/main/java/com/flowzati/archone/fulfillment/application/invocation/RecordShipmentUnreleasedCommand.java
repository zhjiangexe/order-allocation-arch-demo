package com.flowzati.archone.fulfillment.application.invocation;

import java.time.Instant;
import java.util.UUID;

/**
 * 還沒開始揀的出貨單已收回。
 *
 * @param waveId 收回前那一次放行的識別碼
 */
public record RecordShipmentUnreleasedCommand(UUID orderId, UUID shipmentId, UUID waveId, Instant unreleasedAt) {}
