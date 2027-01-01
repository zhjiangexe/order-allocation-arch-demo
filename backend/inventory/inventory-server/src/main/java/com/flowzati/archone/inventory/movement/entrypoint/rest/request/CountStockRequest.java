package com.flowzati.archone.inventory.movement.entrypoint.rest.request;

import com.flowzati.archone.inventory.movement.application.invocation.CountStockCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** 架上一件都沒有、帳上也沒有時，{@code lines} 可以是空的。 */
public record CountStockRequest(
        @NotNull UUID countId,
        @NotBlank String shelfVersion,
        @NotNull List<@NotNull @Valid Line> lines,
        @Size(max = 512) String note) {

    /** {@code damagedQuantity} 另外算，不包含在 {@code goodQuantity} 裡。 */
    public record Line(
            LocalDate expiryDate,
            @NotNull @PositiveOrZero Integer goodQuantity,
            @NotNull @PositiveOrZero Integer damagedQuantity) {

        public CountStockCommand.Counted toCounted() {
            return new CountStockCommand.Counted(expiryDate, goodQuantity, damagedQuantity);
        }
    }

    public String noteOrNull() {
        return note == null || note.isBlank() ? null : note.strip();
    }
}
