package com.flowzati.archone.outbound.process.entrypoint.rest.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * @param requestId 這一次建箱的編號，由呼叫端產生；同一個編號重送不會再建一次
 * @param cartonCount 要建幾箱，每一箱的內容相同
 * @param lines 每一箱裝什麼
 * @param trackingNo 物流單號；之後再填時不填
 * @param weightGrams 每一箱的重量（公克）；之後再填時不填
 */
public record PackCartonsRequest(
        @NotNull UUID requestId,
        @NotNull @Min(1) @Max(200) Integer cartonCount,
        @NotEmpty @Valid List<Line> lines,
        @Size(max = 64) String trackingNo,
        @Min(1) Integer weightGrams) {

    public record Line(
            @NotBlank @Size(max = 64) String skuCode,
            @NotNull @Min(1) Integer quantity) {}
}
