package com.flowzati.archone.fulfillment.application.invocation;

import java.time.Instant;
import java.util.UUID;

/** 出貨單已放行。 */
public record RecordShipmentReleasedCommand(UUID orderId, UUID shipmentId, Instant releasedAt) {}
