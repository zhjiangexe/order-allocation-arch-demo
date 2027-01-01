package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.shipment.application.result.ReleaseQueueEntry;
import java.time.Instant;
import java.util.UUID;

/**
 * @param externalOrderNo 貨主給這張訂單的單號
 * @param deliveryMethod 貨怎麼離開倉庫：{@code CARRIER}、{@code OWN_FLEET} 或 {@code OWNER_PICKUP}
 * @param carrierId 交給物流商時是哪一家；其他方式為 {@code null}
 * @param waveId 目前由哪一個波次放行；還沒放行是 {@code null}
 * @param expeditedAt 調到最前面的時間；沒有調過是 {@code null}
 * @param pickingWorkReady 儲位是否已決定、可以開始揀
 * @param pickingWorkId 揀貨工作；儲位還沒決定是 {@code null}
 * @param pickerId 現在由誰揀；還沒開始或沒有登入功能的部署是 {@code null}
 * @param pickingStartedAt 開始揀的時間；還沒開始是 {@code null}
 * @param pickTaskCount 要揀幾筆（一個儲位的一種效期算一筆）
 * @param confirmedPickTaskCount 已經確認幾筆
 * @param shortUnitCount 揀貨時缺、還沒有著落的件數；沒有缺貨是 0
 * @param waitingForStock 缺貨停下來了，不在任何人手上
 * @param holdingPlace 缺貨停下來時，已揀的貨放在哪裡；沒有是 {@code null}
 * @param cartonCount 已經裝了幾箱，不含已移除的
 * @param loadId 排在哪班車；還沒排是 {@code null}
 */
public record ReleaseQueueEntryResponse(
        UUID shipmentId,
        UUID orderId,
        String externalOrderNo,
        UUID ownerId,
        String deliveryMethod,
        UUID carrierId,
        String status,
        UUID waveId,
        Instant dispatchBy,
        int releasePriority,
        Instant expeditedAt,
        Instant createdAt,
        int lineCount,
        int unitCount,
        boolean pickingWorkReady,
        UUID pickingWorkId,
        UUID pickerId,
        Instant pickingStartedAt,
        int pickTaskCount,
        int confirmedPickTaskCount,
        int shortUnitCount,
        boolean waitingForStock,
        String holdingPlace,
        int cartonCount,
        UUID loadId) {

    public static ReleaseQueueEntryResponse from(ReleaseQueueEntry entry) {
        return new ReleaseQueueEntryResponse(
                entry.shipmentId(),
                entry.orderId(),
                entry.externalOrderNo(),
                entry.ownerId(),
                entry.deliveryMethod().name(),
                entry.carrierId(),
                entry.status().name(),
                entry.waveId(),
                entry.dispatchBy(),
                entry.releasePriority(),
                entry.expeditedAt(),
                entry.createdAt(),
                entry.lineCount(),
                entry.unitCount(),
                entry.pickingWorkReady(),
                entry.pickingWorkId(),
                entry.pickerId(),
                entry.pickingStartedAt(),
                entry.pickTaskCount(),
                entry.confirmedPickTaskCount(),
                entry.shortUnitCount(),
                entry.waitingForStock(),
                entry.holdingPlace(),
                entry.cartonCount(),
                entry.loadId());
    }
}
