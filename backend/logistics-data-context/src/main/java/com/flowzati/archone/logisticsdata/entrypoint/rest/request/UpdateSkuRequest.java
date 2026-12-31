package com.flowzati.archone.logisticsdata.entrypoint.rest.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record UpdateSkuRequest(
        @NotBlank @Size(max = 255) String specName,
        @Positive int weightGram,

        /** 可不填；不填就是沒有條碼。 */
        @Pattern(regexp = NewSkuRequest.BARCODE_PATTERN) String barcode,

        @NotBlank @Size(max = 512) String reason) {}
