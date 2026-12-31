package com.flowzati.archone.outbound.process.entrypoint.rest.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record RemoveCartonsRequest(
        @NotEmpty @Size(max = 200) List<@NotNull UUID> cartonIds,
        @NotBlank @Size(max = 512) String reason) {}
