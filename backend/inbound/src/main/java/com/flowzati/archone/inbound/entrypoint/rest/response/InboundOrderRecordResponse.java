package com.flowzati.archone.inbound.entrypoint.rest.response;

import com.flowzati.archone.inbound.domain.enums.InboundRecordType;
import com.flowzati.archone.inbound.domain.enums.RecordedField;
import com.flowzati.archone.inbound.domain.valueobject.InboundOrderRecord;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record InboundOrderRecordResponse(
        InboundRecordType type,
        Instant at,
        UUID userId,
        UUID arrivalId,
        UUID putawayId,
        List<Change> changes,
        String reason) {

    public record Change(RecordedField field, String skuCode, String before, String after) {}

    public static InboundOrderRecordResponse from(InboundOrderRecord record) {
        return new InboundOrderRecordResponse(
                record.type(),
                record.stamp().at(),
                record.stamp().userId(),
                record.arrivalId(),
                record.putawayId(),
                record.changes().stream()
                        .map(change -> new Change(change.field(), change.skuCode(), change.before(), change.after()))
                        .toList(),
                record.reason());
    }
}
