package com.flowzati.archone.inbound.entrypoint.rest.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record ConfirmPutawayRequest(
        @NotNull UUID putawayId,
        @NotBlank String skuCode,
        @NotNull UUID locationId,
        @NotNull LocalDate inDate,
        /** 沒有效期的商品不填；是否要填由商品的設定決定。 */
        LocalDate expiryDate,
        @Positive int quantity,
        /** 重新點數後確認真的多出來時才填；沒有填寫就不能超過剩餘良品。 */
        @Size(max = 512) String overageReason) {}
