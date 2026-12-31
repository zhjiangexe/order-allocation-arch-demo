package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.loading.application.result.OutboundLoadRecordView;
import java.time.Instant;
import java.util.UUID;

/**
 * @param type {@code OPENED}、{@code CHANGED}、{@code SHIPMENT_ADDED} 或 {@code SHIPMENT_REMOVED}
 * @param dockDoorCodeBefore 改之前的門口；只有 {@code CHANGED} 有
 * @param plannedDepartureAtBefore 改之前的預計離開時間；只有 {@code CHANGED} 有
 * @param externalOrderNo 加入或移出的是哪張單；其他動作為 {@code null}
 * @param userId 操作的人；沒有登入功能的部署為 {@code null}
 * @param reason 改班車與移出一定有
 */
public record OutboundLoadRecordResponse(
        String type,
        Instant at,
        String dockDoorCodeBefore,
        Instant plannedDepartureAtBefore,
        String dockDoorCode,
        Instant plannedDepartureAt,
        String externalOrderNo,
        UUID userId,
        String reason) {

    public static OutboundLoadRecordResponse from(OutboundLoadRecordView record) {
        return new OutboundLoadRecordResponse(
                record.type().name(),
                record.at(),
                record.dockDoorCodeBefore(),
                record.plannedDepartureAtBefore(),
                record.dockDoorCode(),
                record.plannedDepartureAt(),
                record.externalOrderNo(),
                record.userId(),
                record.reason());
    }
}
