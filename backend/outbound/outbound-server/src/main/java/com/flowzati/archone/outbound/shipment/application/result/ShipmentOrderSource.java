package com.flowzati.archone.outbound.shipment.application.result;

import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import java.util.UUID;

/**
 * 出貨單建立時從訂單記下的內容。
 *
 * @param externalOrderNo 貨主給這張訂單的單號
 * @param deliveryMethod 貨怎麼離開倉庫
 * @param carrierId 交給物流商時是哪一家；其他方式為 {@code null}
 * @param shipToZone 配送分區
 * @param shipToAddress 收件地址
 */
public record ShipmentOrderSource(
        String externalOrderNo,
        DeliveryMethod deliveryMethod,
        UUID carrierId,
        String shipToZone,
        String shipToAddress) {}
