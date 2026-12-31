package com.flowzati.archone.outbound.process.entrypoint.rest.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record RemoveShipmentFromLoadRequest(
        @NotNull UUID shipmentId, @NotBlank @Size(max = 512) String reason) {}
