package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.loading.application.result.OutboundLoadRecordView;
import java.time.Instant;
import java.util.UUID;

/**
 * @param type {@code OPENED}、{@code CHANGED}、{@code SHIPMENT_ADDED}、{@code SHIPMENT_REMOVED}、
 *     {@code LOADING_CLOSED}、{@code HANDED_OVER} 或 {@code CANCELLED}
 * @param dockDoorCodeBefore 改之前的門口；只有 {@code CHANGED} 有
 * @param plannedDepartureAtBefore 改之前的預計離開時間；只有 {@code CHANGED} 有
 * @param externalOrderNo 加入或移出的是哪張單；其他動作為 {@code null}
 * @param userId 操作的人；沒有登入功能的部署為 {@code null}
 * @param reason 改班車、移出與取消一定有
 * @param receiverName 簽收的司機或取貨人；只有 {@code HANDED_OVER} 有，物流商的車可能沒填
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
        String reason,
        String receiverName) {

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
                record.reason(),
                record.receiverName());
    }
}
