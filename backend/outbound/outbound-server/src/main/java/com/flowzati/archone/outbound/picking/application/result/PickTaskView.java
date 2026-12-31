package com.flowzati.archone.outbound.picking.application.result;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Outbound 實揀任務的唯讀表示。
 *
 * @param expiryDate 要拿的效期；沒有效期的商品為 {@code null}
 * @param mixedExpiry 這個儲位同一個商品還有別的效期，拿的時候要確認效期
 */
public record PickTaskView(
        UUID pickTaskId,
        UUID orderLineId,
        UUID moveId,
        String skuCode,
        UUID sourceLocationId,
        int requestedQuantity,
        LocalDate expiryDate,
        boolean mixedExpiry,
        int pickedQuantity,
        String status,
        Instant confirmedAt) {}
