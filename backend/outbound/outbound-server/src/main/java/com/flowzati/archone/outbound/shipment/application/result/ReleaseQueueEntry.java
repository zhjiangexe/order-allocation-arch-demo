package com.flowzati.archone.outbound.shipment.application.result;

import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * 佇列中的一張出貨單：待放行到正在包裝，以及已經包好但還沒排進班車的。
 *
 * @param externalOrderNo 貨主給這張訂單的單號
 * @param deliveryMethod 貨怎麼離開倉庫
 * @param carrierId 交給物流商時是哪一家；其他方式為 {@code null}
 * @param waveId 目前由哪一個波次放行；還沒放行是 {@code null}
 * @param expeditedAt 調到最前面的時間；沒有調過是 {@code null}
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
public record ReleaseQueueEntry(
        UUID shipmentId,
        UUID orderId,
        String externalOrderNo,
        UUID ownerId,
        DeliveryMethod deliveryMethod,
        UUID carrierId,
        ShipmentStatus status,
        UUID waveId,
        Instant dispatchBy,
        int releasePriority,
        Instant expeditedAt,
        Instant createdAt,
        int lineCount,
        int unitCount,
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

    /** 儲位是否已決定、可以開始揀。 */
    public boolean pickingWorkReady() {
        return pickingWorkId != null;
    }
}
