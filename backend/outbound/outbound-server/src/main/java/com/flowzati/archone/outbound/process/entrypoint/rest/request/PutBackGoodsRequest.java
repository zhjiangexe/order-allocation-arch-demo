package com.flowzati.archone.outbound.process.entrypoint.rest.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * @param putbackId 由畫面產生，重送時用同一個
 * @param locationId 掃到的儲位，可以不是原本拿貨的那一格
 * @param scannedSkuCode 掃到的商品；掃不了改用手動確認時可以不填
 * @param unscannableReason 掃不了的原因；有掃描時不填
 */
public record PutBackGoodsRequest(
        @NotNull UUID putbackId,
        @NotNull UUID pickTaskId,
        @NotNull UUID locationId,
        @Size(max = 64) String scannedSkuCode,
        @NotNull @Positive Integer quantity,
        @Size(max = 512) String unscannableReason) {}
