package com.flowzati.archone.fulfillment.entrypoint.rest.response;

import com.flowzati.archone.fulfillment.application.enums.OrderRecordSource;
import com.flowzati.archone.fulfillment.application.result.OrderRecordEntry;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderRecordResponse(
        OrderRecordSource source, String type, Instant at, UUID userId, String reason, List<Line> lines) {

    public record Line(UUID locationId, String skuCode, int quantity) {}

    public static OrderRecordResponse from(OrderRecordEntry entry) {
        return new OrderRecordResponse(
                entry.source(),
                entry.type(),
                entry.at(),
                entry.userId(),
                entry.reason(),
                entry.lines().stream()
                        .map(line -> new Line(line.locationId(), line.skuCode(), line.quantity()))
                        .toList());
    }
}
