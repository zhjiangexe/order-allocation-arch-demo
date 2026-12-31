package com.flowzati.archone.outbound.process.entrypoint.rest.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * 兩個值都要送；不填代表清掉。
 *
 * @param weightGrams 重量（公克）
 */
public record ChangeCartonShippingDetailsRequest(
        @Size(max = 64) String trackingNo, @Min(1) Integer weightGrams) {}
