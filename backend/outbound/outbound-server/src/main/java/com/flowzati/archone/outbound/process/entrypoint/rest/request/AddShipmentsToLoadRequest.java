package com.flowzati.archone.outbound.process.entrypoint.rest.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record AddShipmentsToLoadRequest(
        @NotEmpty @Size(max = 500) List<@NotNull UUID> shipmentIds) {}
