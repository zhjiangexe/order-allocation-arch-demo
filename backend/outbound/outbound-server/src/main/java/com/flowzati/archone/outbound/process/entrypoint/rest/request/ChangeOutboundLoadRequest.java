package com.flowzati.archone.outbound.process.entrypoint.rest.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public record ChangeOutboundLoadRequest(
        @NotNull UUID dockDoorId,
        @NotNull Instant plannedDepartureAt,
        @NotBlank @Size(max = 512) String reason) {}
