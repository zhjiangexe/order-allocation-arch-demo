package com.flowzati.archone.outbound.process.application.invocation;

import java.time.Instant;
import java.util.UUID;

public record StopCancellingShipmentCommand(UUID shipmentId, UUID cancellationRequestId, Instant stoppedAt) {}
