package com.flowzati.archone.fulfillment.application.invocation;

import com.flowzati.archone.fulfillment.application.enums.OutboundCancellationOutcome;
import java.time.Instant;
import java.util.UUID;

/** Transport-independent Outbound outcome correlated with the immutable cancellation request. */
public record OutboundCancellationOutcomeCommand(
        UUID requestId, UUID orderId, Instant requestedAt, String reason, OutboundCancellationOutcome outcome) {}
