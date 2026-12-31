package com.flowzati.archone.outbound.shipment.application.invocation;

import java.time.Instant;
import java.util.UUID;

/** @param handedOverBy 確認交接的人；系統做的為 {@code null} */
public record HandOverShipmentCommand(UUID shipmentId, Instant handedOverAt, UUID handedOverBy) {}
