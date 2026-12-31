package com.flowzati.archone.outbound.shipment.application.invocation;

import java.time.Instant;
import java.util.UUID;

public record HandOverShipmentCommand(UUID shipmentId, Instant handedOverAt) {}
