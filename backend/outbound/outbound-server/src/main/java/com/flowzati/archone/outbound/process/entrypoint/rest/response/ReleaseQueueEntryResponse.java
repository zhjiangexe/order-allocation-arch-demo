package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.shipment.application.result.ReleaseQueueEntry;
import java.time.Instant;
import java.util.UUID;

/**
 * @param externalOrderNo 貨主給這張訂單的單號
 * @param waveId 目前由哪一個波次放行；還沒放行是 {@code null}
 * @param expeditedAt 調到最前面的時間；沒有調過是 {@code null}
 * @param pickingWorkReady 儲位是否已決定、可以開始揀
 */
public record ReleaseQueueEntryResponse(
        UUID shipmentId,
        UUID orderId,
        String externalOrderNo,
        UUID ownerId,
        String status,
        UUID waveId,
        Instant dispatchBy,
        int releasePriority,
        Instant expeditedAt,
        Instant createdAt,
        int lineCount,
        int unitCount,
        boolean pickingWorkReady) {

    public static ReleaseQueueEntryResponse from(ReleaseQueueEntry entry) {
        return new ReleaseQueueEntryResponse(
                entry.shipmentId(),
                entry.orderId(),
                entry.externalOrderNo(),
                entry.ownerId(),
                entry.status().name(),
                entry.waveId(),
                entry.dispatchBy(),
                entry.releasePriority(),
                entry.expeditedAt(),
                entry.createdAt(),
                entry.lineCount(),
                entry.unitCount(),
                entry.pickingWorkReady());
    }
}
