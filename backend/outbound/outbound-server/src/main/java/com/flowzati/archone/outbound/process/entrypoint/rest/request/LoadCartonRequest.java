package com.flowzati.archone.outbound.process.entrypoint.rest.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoadCartonRequest(@NotBlank @Size(max = 32) String cartonNo) {}
