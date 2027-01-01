package com.flowzati.archone.outbound.process.entrypoint.rest.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** @param reportId 由畫面產生，重送時用同一個 */
public record ReportUnreturnedGoodsRequest(
        @NotNull UUID reportId,
        @NotNull UUID pickTaskId,
        @NotNull @Positive Integer quantity,
        @NotBlank @Size(max = 512) String reason) {}
