package com.flowzati.archone.logisticsdata.entrypoint.rest.request;

import com.flowzati.archone.logisticsdata.application.invocation.NewSku;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** 編碼會放進網址，因此只接受英文字母、數字與 {@code . _ -}。 */
public record NewSkuRequest(
        @NotNull @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9._-]{0,63}")
        String skuCode,

        @NotBlank @Size(max = 255) String specName,
        @Positive int weightGram) {

    public NewSku toNewSku() {
        return new NewSku(skuCode, specName, weightGram);
    }
}
