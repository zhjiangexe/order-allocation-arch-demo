package com.flowzati.archone.inventory.movement.entrypoint.rest.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** {@code expectedOnHandQuantity} 是畫面上看到的現有數量；實際已改變時會被拒絕。 */
public record CorrectStockQuantityRequest(
        @NotNull UUID correctionId,
        @NotNull @PositiveOrZero Integer expectedOnHandQuantity,
        @NotNull @PositiveOrZero Integer actualOnHandQuantity,
        @NotBlank @Size(max = 512) String reason) {}
