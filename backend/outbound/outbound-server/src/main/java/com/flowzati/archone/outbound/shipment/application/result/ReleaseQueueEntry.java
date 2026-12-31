package com.flowzati.archone.outbound.shipment.application.result;

import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * 佇列中的一張出貨單。
 *
 * @param externalOrderNo 貨主給這張訂單的單號
 * @param waveId 目前由哪一個波次放行；還沒放行是 {@code null}
 * @param expeditedAt 調到最前面的時間；沒有調過是 {@code null}
 * @param pickingWorkReady 儲位是否已決定、可以開始揀
 */
public record ReleaseQueueEntry(
        UUID shipmentId,
        UUID orderId,
        String externalOrderNo,
        UUID ownerId,
        ShipmentStatus status,
        UUID waveId,
        Instant dispatchBy,
        int releasePriority,
        Instant expeditedAt,
        Instant createdAt,
        int lineCount,
        int unitCount,
        boolean pickingWorkReady) {}
