package com.flowzati.archone.logisticsdata.entrypoint.rest.request;

import com.flowzati.archone.logisticsdata.domain.enums.TemperatureZoneType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;

/** 編碼會放進網址，因此只接受英文字母、數字與 {@code . _ -}。 */
public record CreateProductRequest(
        @NotNull @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9._-]{0,63}")
        String productCode,

        @NotBlank @Size(max = 255) String name,
        @NotNull TemperatureZoneType temperatureZone,
        @NotNull Boolean hasExpiryDate,
        @PositiveOrZero Integer recountDifferenceLimit,
        /** 出貨時至少還要剩幾天才到期；沒有填就是 0。 */
        @Min(0) @Max(3650) Integer minRemainingDays,
        @NotEmpty List<@NotNull @Valid NewSkuRequest> skus) {}
