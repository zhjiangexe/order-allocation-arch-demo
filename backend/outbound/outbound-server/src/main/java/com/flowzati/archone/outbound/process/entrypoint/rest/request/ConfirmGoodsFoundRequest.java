package com.flowzati.archone.outbound.process.entrypoint.rest.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** @param lines 每一筆揀走的貨都要有，一次說完整張單 */
public record ConfirmGoodsFoundRequest(
        @NotEmpty @Size(max = 1000) List<@NotNull @Valid Line> lines) {

    /** @param reason 找到的比揀走的少時一定要填 */
    public record Line(
            @NotNull UUID pickTaskId,
            @NotNull @Min(0) Integer quantity,
            @Size(max = 512) String reason) {}
}
