package com.flowzati.archone.outbound.process.application.invocation;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import java.time.Instant;
import java.util.UUID;

/**
 * @param putbackId 由畫面產生；重送時認得出是同一筆
 * @param locationId 實際放回的儲位，可以不是原本拿貨的那一格
 * @param scannedSkuCode 掃到的商品；掃不了時為 {@code null}，並寫原因
 */
public record PutBackGoodsCommand(
        UUID putbackWorkId,
        AccessibleOwners owners,
        UUID userId,
        UUID putbackId,
        UUID pickTaskId,
        UUID locationId,
        String scannedSkuCode,
        int quantity,
        String unscannableReason,
        Instant putBackAt) {}
