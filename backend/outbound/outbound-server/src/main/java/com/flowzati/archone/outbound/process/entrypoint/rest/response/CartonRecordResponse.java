package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.packing.application.result.CartonRecordView;
import java.time.Instant;
import java.util.UUID;

/**
 * @param type {@code PACKED}、{@code SHIPPING_DETAILS_CHANGED}、{@code REMOVED} 或 {@code CANCELLED}
 * @param trackingNoBefore 改之前的物流單號；只有 {@code SHIPPING_DETAILS_CHANGED} 有意義
 * @param weightGramsBefore 改之前的重量（公克）；只有 {@code SHIPPING_DETAILS_CHANGED} 有意義
 * @param userId 操作的人；系統做的為 {@code null}
 * @param reason 原因；移除一定有
 */
public record CartonRecordResponse(
        String type,
        Instant at,
        String trackingNoBefore,
        Integer weightGramsBefore,
        String trackingNo,
        Integer weightGrams,
        UUID userId,
        String reason) {

    public static CartonRecordResponse from(CartonRecordView record) {
        return new CartonRecordResponse(
                record.type().name(),
                record.at(),
                record.trackingNoBefore(),
                record.weightGramsBefore(),
                record.trackingNo(),
                record.weightGrams(),
                record.userId(),
                record.reason());
    }
}
