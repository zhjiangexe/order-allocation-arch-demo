package com.flowzati.archone.inbound.application.invocation;

import java.time.Instant;
import java.util.UUID;

public record ConfirmArrivalCommand(UUID inboundOperationId, Instant arrivedAt) {}
