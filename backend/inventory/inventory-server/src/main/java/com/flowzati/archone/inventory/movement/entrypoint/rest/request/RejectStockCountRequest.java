package com.flowzati.archone.inventory.movement.entrypoint.rest.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectStockCountRequest(
        @NotBlank @Size(max = 512) String reason) {}
