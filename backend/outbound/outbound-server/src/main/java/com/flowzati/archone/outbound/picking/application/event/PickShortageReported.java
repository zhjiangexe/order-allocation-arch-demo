package com.flowzati.archone.outbound.picking.application.event;

import com.flowzati.archone.outbound.picking.domain.enums.PickShortageReason;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * 揀貨的人在一格拿不到要拿的數量。
 *
 * @param expiryDate 原本要拿的效期；沒有效期的商品為 {@code null}
 * @param reportedBy 回報的人；沒有登入功能的部署為 {@code null}
 */
public record PickShortageReported(
        UUID pickTaskId,
        UUID shipmentId,
        UUID stockOperationId,
        UUID orderId,
        UUID moveId,
        UUID sourceLocationId,
        LocalDate expiryDate,
        int shortQuantity,
        PickShortageReason reason,
        Instant reportedAt,
        UUID reportedBy) {

    public PickShortageReported {
        Objects.requireNonNull(pickTaskId, "Pick task ID is required");
        Objects.requireNonNull(shipmentId, "Shipment ID is required");
        Objects.requireNonNull(stockOperationId, "Stock operation ID is required");
        Objects.requireNonNull(orderId, "Order ID is required");
        Objects.requireNonNull(moveId, "Move ID is required");
        Objects.requireNonNull(sourceLocationId, "Source location ID is required");
        Objects.requireNonNull(reason, "Shortage reason is required");
        Objects.requireNonNull(reportedAt, "Report time is required");
        if (shortQuantity <= 0) {
            throw new IllegalArgumentException("Short quantity must be positive");
        }
    }
}
