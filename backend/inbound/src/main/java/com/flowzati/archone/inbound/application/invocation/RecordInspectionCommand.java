package com.flowzati.archone.inbound.application.invocation;

import java.time.Instant;
import java.util.UUID;

public record RecordInspectionCommand(UUID inboundOperationId, boolean accepted, String reason, Instant inspectedAt) {}
