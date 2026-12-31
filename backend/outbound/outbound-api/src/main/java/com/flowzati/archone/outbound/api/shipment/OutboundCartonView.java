package com.flowzati.archone.outbound.api.shipment;

import java.util.List;

/**
 * 出貨單的一個箱子；包裝時移除的箱子不在裡面。
 *
 * @param status {@code PACKED}（裝好了）或 {@code CANCELLED}（訂單取消）
 * @param trackingNo 物流單號；沒有填為 {@code null}
 * @param weightGrams 重量（公克）；沒有填為 {@code null}
 */
public record OutboundCartonView(
        String cartonNo, String status, String trackingNo, Integer weightGrams, List<OutboundCartonLineView> lines) {

    public OutboundCartonView {
        lines = List.copyOf(lines);
    }
}
