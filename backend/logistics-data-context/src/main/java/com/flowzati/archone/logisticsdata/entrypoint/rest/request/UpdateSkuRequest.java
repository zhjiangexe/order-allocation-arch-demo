package com.flowzati.archone.logisticsdata.entrypoint.rest.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record UpdateSkuRequest(
        @NotBlank @Size(max = 255) String specName,
        @Positive int weightGram,
        @NotBlank @Size(max = 512) String reason) {}
