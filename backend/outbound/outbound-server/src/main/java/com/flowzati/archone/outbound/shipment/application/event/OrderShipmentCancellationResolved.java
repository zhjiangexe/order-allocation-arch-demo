package com.flowzati.archone.outbound.shipment.application.event;

import com.flowzati.archone.outbound.shipment.application.enums.OrderShipmentCancellationOutcome;
import java.time.Instant;
import java.util.UUID;

/** Outbound found no Shipment to cancel, or could not accept cancellation. */
public record OrderShipmentCancellationResolved(
        UUID requestId, UUID orderId, Instant requestedAt, String reason, OrderShipmentCancellationOutcome outcome) {}
