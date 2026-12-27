package com.flowzati.archone.inventory.balance.entrypoint.rest.response;

import com.flowzati.archone.inventory.balance.domain.enums.StockRecordType;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockRecord;
import com.flowzati.archone.inventory.balance.domain.valueobject.StockRecordChange;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record StockRecordResponse(
        StockRecordType type,
        UUID referenceId,
        Instant at,
        UUID userId,
        UUID ownerId,
        UUID inboundOrderId,
        List<Change> changes,
        String reason) {

    public record Change(
            UUID stockQuantId,
            UUID locationId,
            String sku,
            LocalDate inDate,
            LocalDate expiryDate,
            int onHandBefore,
            int onHandAfter) {

        private static Change from(StockRecordChange change) {
            return new Change(
                    change.stockQuantId(),
                    change.locationId(),
                    change.skuCode(),
                    change.inDate(),
                    change.expiryDate(),
                    change.onHandBefore(),
                    change.onHandAfter());
        }
    }

    public static StockRecordResponse from(StockRecord stockRecord) {
        return new StockRecordResponse(
                stockRecord.type(),
                stockRecord.referenceId(),
                stockRecord.at(),
                stockRecord.userId(),
                stockRecord.ownerId(),
                stockRecord.inboundOrderId(),
                stockRecord.changes().stream().map(Change::from).toList(),
                stockRecord.reason());
    }
}
