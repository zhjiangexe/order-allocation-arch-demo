package com.flowzati.archone.outbound.shipment.application.result;

import java.time.Instant;
import java.util.UUID;

/**
 * 出貨單排在哪班車上。
 *
 * @param status {@code OPEN}、{@code LOADING_CLOSED} 或 {@code HANDED_OVER}
 * @param handedOverAt 交接時間；還沒交接為 {@code null}
 * @param receiverName 簽收的司機或取貨人；還沒交接，或物流商的車沒有填，為 {@code null}
 */
public record ShipmentLoadView(
        UUID loadId,
        String status,
        String dockDoorCode,
        Instant plannedDepartureAt,
        Instant handedOverAt,
        String receiverName) {}
