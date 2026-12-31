package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.packing.application.result.CartonRecordView;
import java.time.Instant;
import java.util.UUID;

/**
 * @param type {@code PACKED}、{@code SHIPPING_DETAILS_CHANGED}、{@code STAGED}、{@code LOADED}、{@code UNLOADED}、
 *     {@code REMOVED} 或 {@code CANCELLED}
 * @param trackingNoBefore 改之前的物流單號；只有 {@code SHIPPING_DETAILS_CHANGED} 有意義
 * @param weightGramsBefore 改之前的重量（公克）；只有 {@code SHIPPING_DETAILS_CHANGED} 有意義
 * @param dockDoorCodeBefore 改之前在哪個門口；只有 {@code STAGED} 有意義
 * @param dockDoorCode 這件事之後在哪個門口；還沒集貨為 {@code null}
 * @param userId 操作的人；系統做的為 {@code null}
 * @param reason 原因；移除與搬下車一定有
 */
public record CartonRecordResponse(
        String type,
        Instant at,
        String trackingNoBefore,
        Integer weightGramsBefore,
        String trackingNo,
        Integer weightGrams,
        String dockDoorCodeBefore,
        String dockDoorCode,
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
                record.dockDoorCodeBefore(),
                record.dockDoorCode(),
                record.userId(),
                record.reason());
    }
}
