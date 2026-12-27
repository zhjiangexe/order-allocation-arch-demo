package com.flowzati.archone.inventory.movement.entrypoint.rest.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record CorrectStockExpiryRequest(
        @NotNull UUID correctionId,
        @NotNull @Positive Integer quantity,
        @NotNull LocalDate actualExpiryDate,
        @NotBlank @Size(max = 512) String reason) {}
