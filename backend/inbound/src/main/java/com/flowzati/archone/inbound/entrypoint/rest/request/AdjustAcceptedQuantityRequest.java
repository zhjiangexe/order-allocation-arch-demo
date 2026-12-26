package com.flowzati.archone.inbound.entrypoint.rest.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record AdjustAcceptedQuantityRequest(
        @NotBlank String skuCode,
        /** 調整後的良品數量，不是增減量。 */
        @NotNull @PositiveOrZero Integer acceptedQuantity,
        /** 調低後又不足時必填，意思與驗收時相同。 */
        Boolean moreExpected,
        @NotBlank @Size(max = 512) String reason) {}
