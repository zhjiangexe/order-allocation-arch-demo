package com.flowzati.archone.outbound.shipment.application.result;

import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import java.util.Map;
import java.util.UUID;

/**
 * 出貨單建立時從訂單記下的內容。
 *
 * @param externalOrderNo 貨主給這張訂單的單號
 * @param deliveryMethod 貨怎麼離開倉庫
 * @param carrierId 交給物流商時是哪一家；其他方式為 {@code null}
 * @param shipToZone 配送分區
 * @param shipToAddress 收件地址
 * @param minRemainingDays 每一筆訂單明細要求出貨時至少剩幾天；沒有效期的商品不在裡面
 */
public record ShipmentOrderSource(
        String externalOrderNo,
        DeliveryMethod deliveryMethod,
        UUID carrierId,
        String shipToZone,
        String shipToAddress,
        Map<UUID, Integer> minRemainingDays) {

    public ShipmentOrderSource {
        minRemainingDays = Map.copyOf(minRemainingDays);
    }
}
