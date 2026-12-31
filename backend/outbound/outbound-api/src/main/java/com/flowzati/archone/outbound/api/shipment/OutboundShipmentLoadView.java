package com.flowzati.archone.outbound.api.shipment;

import java.time.Instant;
import java.util.UUID;

/**
 * 出貨單排在哪班車上。
 *
 * @param status {@code OPEN}、{@code LOADING_CLOSED}（停止加箱）或 {@code HANDED_OVER}（已交接）
 * @param handedOverAt 交接時間；還沒交接為 {@code null}
 * @param receiverName 簽收的司機或取貨人；還沒交接，或物流商的車沒有填，為 {@code null}
 */
public record OutboundShipmentLoadView(
        UUID loadId,
        String status,
        String dockDoorCode,
        Instant plannedDepartureAt,
        Instant handedOverAt,
        String receiverName) {}
