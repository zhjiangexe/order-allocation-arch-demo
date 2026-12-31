package com.flowzati.archone.outbound.process.entrypoint.rest.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelLoadRequest(@NotBlank @Size(max = 512) String reason) {}
