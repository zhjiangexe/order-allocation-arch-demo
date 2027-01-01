package com.flowzati.archone.inventory.movement.entrypoint.rest.response;

import com.flowzati.archone.inventory.movement.domain.enums.StockCountStatus;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockCount;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockCountLine;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record StockCountResponse(
        UUID countId,
        UUID recountId,
        StockCountStatus status,
        boolean confirmationRequired,
        List<Line> lines,
        String note,
        Instant countedAt,
        UUID countedBy,
        Instant decidedAt,
        UUID decidedBy,
        String rejectionReason) {

    /** {@code difference} 是庫存要加或減幾件。 */
    public record Line(LocalDate expiryDate, int shelfQuantity, int goodQuantity, int damagedQuantity, int difference) {

        private static Line from(StockCountLine line) {
            return new Line(
                    line.expiryDate(),
                    line.shelfQuantity(),
                    line.goodQuantity(),
                    line.damagedQuantity(),
                    line.difference());
        }
    }

    public static StockCountResponse from(StockCount count) {
        return new StockCountResponse(
                count.countId(),
                count.recountId(),
                count.status(),
                count.confirmationRequired(),
                count.lines().stream().map(Line::from).toList(),
                count.note(),
                count.countedAt(),
                count.countedBy(),
                count.decidedAt(),
                count.decidedBy(),
                count.rejectionReason());
    }
}
