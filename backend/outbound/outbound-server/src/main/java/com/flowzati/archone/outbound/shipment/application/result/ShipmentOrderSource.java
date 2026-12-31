package com.flowzati.archone.outbound.shipment.application.result;

/**
 * 出貨單建立時從訂單記下的內容。
 *
 * @param externalOrderNo 貨主給這張訂單的單號
 */
public record ShipmentOrderSource(String externalOrderNo) {}
