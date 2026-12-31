package com.flowzati.archone.outbound.settings.entrypoint.rest.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateOutboundSettingsRequest(
        @NotNull Boolean stagingRequired,
        @NotBlank @Size(max = 512) String reason) {}
