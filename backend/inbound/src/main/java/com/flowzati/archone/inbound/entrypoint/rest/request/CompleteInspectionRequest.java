package com.flowzati.archone.inbound.entrypoint.rest.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;

/** 只列出這一車有到的商品。 */
public record CompleteInspectionRequest(
        @NotEmpty @Valid List<Line> lines,
        /** 良品還沒到齊時必填：{@code true} 還會再送，{@code false} 就這些了。 */
        Boolean moreExpected) {

    /** 數量用 wrapper，沒填與填 0 才分得出來。 */
    public record Line(
            @NotBlank String skuCode,
            @NotNull @PositiveOrZero Integer acceptedQuantity,
            @NotNull @PositiveOrZero Integer damagedQuantity) {}
}
