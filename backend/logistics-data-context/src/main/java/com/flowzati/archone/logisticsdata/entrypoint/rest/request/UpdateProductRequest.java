package com.flowzati.archone.logisticsdata.entrypoint.rest.request;

import com.flowzati.archone.logisticsdata.domain.enums.TemperatureZoneType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record UpdateProductRequest(
        @NotBlank @Size(max = 255) String name,
        @NotNull TemperatureZoneType temperatureZone,
        @NotNull Boolean hasExpiryDate,
        @PositiveOrZero Integer recountDifferenceLimit,
        /** 出貨時至少還要剩幾天才到期；沒有填就是 0。 */
        @Min(0) @Max(3650) Integer minRemainingDays,
        @NotBlank @Size(max = 512) String reason) {}
