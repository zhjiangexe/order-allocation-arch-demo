package com.flowzati.archone.inventory.movement.entrypoint.rest.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record RequestStockRecountRequest(
        @NotNull UUID requestId, @NotBlank @Size(max = 512) String reason) {}
