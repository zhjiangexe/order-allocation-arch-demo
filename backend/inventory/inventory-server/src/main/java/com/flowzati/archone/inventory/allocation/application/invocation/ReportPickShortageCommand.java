package com.flowzati.archone.inventory.allocation.application.invocation;

import com.flowzati.archone.inventory.movement.domain.enums.PickShortageReason;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * 揀貨的人在一格拿不到要拿的數量。
 *
 * @param expiryDate 原本要拿的效期；沒有效期的商品為 {@code null}
 * @param reportedBy 回報的人；沒有登入功能的部署為 {@code null}
 */
public record ReportPickShortageCommand(
        UUID pickTaskId,
        UUID stockOperationId,
        UUID stockMoveId,
        UUID locationId,
        LocalDate expiryDate,
        int quantity,
        PickShortageReason reason,
        Instant reportedAt,
        UUID reportedBy) {

    public ReportPickShortageCommand {
        if (pickTaskId == null
                || stockOperationId == null
                || stockMoveId == null
                || locationId == null
                || reason == null
                || reportedAt == null) {
            throw new IllegalArgumentException(
                    "Pick shortage requires pick task, operation, move, location, reason and time");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Short quantity must be positive");
        }
    }
}
