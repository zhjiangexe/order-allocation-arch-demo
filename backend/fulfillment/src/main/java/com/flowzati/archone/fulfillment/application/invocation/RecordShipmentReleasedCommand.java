package com.flowzati.archone.fulfillment.application.invocation;

import java.time.Instant;
import java.util.UUID;

/**
 * 出貨單已放行。
 *
 * @param waveId 這一次放行的識別碼；升級前送出的事件沒有這一項
 */
public record RecordShipmentReleasedCommand(UUID orderId, UUID shipmentId, UUID waveId, Instant releasedAt) {}
