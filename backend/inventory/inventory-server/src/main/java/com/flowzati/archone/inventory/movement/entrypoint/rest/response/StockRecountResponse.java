package com.flowzati.archone.inventory.movement.entrypoint.rest.response;

import com.flowzati.archone.inventory.movement.application.result.StockRecountView;
import com.flowzati.archone.inventory.movement.domain.enums.RecountCause;
import com.flowzati.archone.inventory.movement.domain.valueobject.RecountReport;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** 還沒數之前看不到帳上數量；{@code expiryDates} 只說要分開數哪幾種效期。 */
public record StockRecountResponse(
        UUID recountId,
        UUID ownerId,
        UUID locationId,
        String sku,
        Instant openedAt,
        Instant closedAt,
        List<LocalDate> expiryDates,
        String shelfVersion,
        List<Report> reports,
        List<StockCountResponse> counts) {

    public record Report(RecountCause cause, Integer quantity, String reason, Instant reportedAt, UUID reportedBy) {

        private static Report from(RecountReport report) {
            return new Report(
                    report.cause(), report.quantity(), report.reason(), report.reportedAt(), report.reportedBy());
        }
    }

    public static StockRecountResponse from(StockRecountView view) {
        return new StockRecountResponse(
                view.recountId(),
                view.ownerId(),
                view.locationId(),
                view.skuCode(),
                view.openedAt(),
                view.closedAt(),
                view.expiryDates(),
                view.shelfVersion(),
                view.reports().stream().map(Report::from).toList(),
                view.counts().stream().map(StockCountResponse::from).toList());
    }
}
