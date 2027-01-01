package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.process.application.result.ShortDatedShipment;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ShortDatedShipmentResponse(
        UUID shipmentId,
        UUID orderId,
        String externalOrderNo,
        UUID facilityId,
        String status,
        Instant dispatchBy,
        List<GoodsResponse> goods) {

    public static ShortDatedShipmentResponse from(ShortDatedShipment shipment) {
        return new ShortDatedShipmentResponse(
                shipment.shipmentId(),
                shipment.orderId(),
                shipment.externalOrderNo(),
                shipment.facilityId(),
                shipment.status().name(),
                shipment.dispatchBy(),
                shipment.goods().stream()
                        .map(goods -> new GoodsResponse(
                                goods.skuCode(), goods.quantity(), goods.expiryDate(), goods.requiredExpiryDate()))
                        .toList());
    }

    /** @param requiredExpiryDate 今天出貨的話，效期至少要到哪一天 */
    public record GoodsResponse(String skuCode, int quantity, LocalDate expiryDate, LocalDate requiredExpiryDate) {}
}
