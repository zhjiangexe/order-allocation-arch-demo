package com.flowzati.archone.logisticsdata.entrypoint.rest.request;

import com.flowzati.archone.logisticsdata.domain.enums.TemperatureZoneType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record UpdateProductRequest(
        @NotBlank @Size(max = 255) String name,
        @NotNull TemperatureZoneType temperatureZone,
        @NotNull Boolean hasExpiryDate,
        @PositiveOrZero Integer recountDifferenceLimit,
        @NotBlank @Size(max = 512) String reason) {}
