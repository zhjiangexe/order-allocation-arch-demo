package com.flowzati.archone.inbound.entrypoint.rest.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CreateInboundOrderRequest(
        @NotNull UUID inboundOrderId,
        @NotNull UUID ownerId,
        @NotNull UUID facilityId,
        @NotBlank @Size(max = 128) String externalOrderNo,
        @NotNull LocalDate expectedArrivalDate,
        @Size(max = 1000) String note,
        /** 已知道同一貨主有相同單號的入庫單，仍要建立；省略時視為否。 */
        Boolean duplicateOrderNoConfirmed,
        @NotEmpty @Valid List<Line> lines) {

    public record Line(@NotBlank String skuCode, @Positive int expectedQuantity) {}
}
