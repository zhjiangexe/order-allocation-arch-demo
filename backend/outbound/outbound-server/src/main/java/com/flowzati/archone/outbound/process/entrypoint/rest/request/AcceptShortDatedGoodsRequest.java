package com.flowzati.archone.outbound.process.entrypoint.rest.request;

import com.flowzati.archone.outbound.process.application.invocation.AcceptShortDatedGoodsCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** @param batches 畫面上列出、貨主同意照出的那幾批 */
public record AcceptShortDatedGoodsRequest(
        @NotEmpty @Size(max = 500) List<@NotNull @Valid Batch> batches,
        @NotBlank @Size(max = 512) String reason) {

    public Set<AcceptShortDatedGoodsCommand.Batch> toBatches() {
        return batches.stream()
                .map(batch -> new AcceptShortDatedGoodsCommand.Batch(batch.skuCode(), batch.expiryDate()))
                .collect(Collectors.toSet());
    }

    public record Batch(@NotBlank String skuCode, @NotNull LocalDate expiryDate) {}
}
