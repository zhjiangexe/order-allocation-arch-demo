package com.flowzati.archone.outbound.process.application.result;

import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 交接清單：這班車載走的每一張單與每一箱，給司機或取貨人簽名。停止加箱之後才有。
 *
 * @param carrierId 哪一家物流商；自己的車與貨主自取為 {@code null}
 * @param handedOverAt 交接時間；還沒確認交接為 {@code null}
 * @param receiverName 簽收的人；還沒確認交接，或物流商的車沒有填，為 {@code null}
 * @param shipments 依貨主單號排序
 */
public record HandoverManifestView(
        UUID loadId,
        UUID facilityId,
        DeliveryMethod deliveryMethod,
        UUID carrierId,
        String dockDoorCode,
        Instant plannedDepartureAt,
        Instant loadingClosedAt,
        Instant handedOverAt,
        String receiverName,
        List<ManifestShipment> shipments) {

    public HandoverManifestView {
        shipments = List.copyOf(shipments);
    }

    public record ManifestShipment(
            UUID shipmentId,
            String externalOrderNo,
            UUID ownerId,
            String shipToZone,
            String shipToAddress,
            List<ManifestCarton> cartons) {

        public ManifestShipment {
            cartons = List.copyOf(cartons);
        }
    }

    /**
     * @param trackingNo 物流單號；沒有填為 {@code null}
     * @param weightGrams 重量（公克）；沒有填為 {@code null}
     */
    public record ManifestCarton(String cartonNo, String trackingNo, Integer weightGrams) {}
}
