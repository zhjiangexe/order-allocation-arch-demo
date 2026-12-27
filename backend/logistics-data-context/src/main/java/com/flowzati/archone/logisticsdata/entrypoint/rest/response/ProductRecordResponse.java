package com.flowzati.archone.logisticsdata.entrypoint.rest.response;

import com.flowzati.archone.logisticsdata.domain.enums.ProductRecordType;
import com.flowzati.archone.logisticsdata.domain.enums.RecordedField;
import com.flowzati.archone.logisticsdata.domain.valueobject.ProductRecord;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ProductRecordResponse(
        ProductRecordType type, Instant at, UUID userId, String skuCode, List<Change> changes, String reason) {

    public record Change(RecordedField field, String before, String after) {}

    public static ProductRecordResponse from(ProductRecord productRecord) {
        return new ProductRecordResponse(
                productRecord.type(),
                productRecord.at(),
                productRecord.userId(),
                productRecord.skuCode(),
                productRecord.changes().stream()
                        .map(change -> new Change(change.field(), change.before(), change.after()))
                        .toList(),
                productRecord.reason());
    }
}
