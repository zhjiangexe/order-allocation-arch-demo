package com.flowzati.archone.logisticsdata.entrypoint.rest.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateCarrierRequest(
        @NotNull @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9._-]{0,63}")
        String code,

        @NotBlank @Size(max = 255) String name,
        @NotNull Boolean weightRequired,
        @NotNull Boolean sharedTrackingNoAllowed,
        @NotNull Boolean disabled,
        @NotBlank @Size(max = 512) String reason) {}
