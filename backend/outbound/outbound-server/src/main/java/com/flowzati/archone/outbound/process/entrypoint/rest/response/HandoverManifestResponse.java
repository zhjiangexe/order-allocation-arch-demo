package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.process.application.result.HandoverManifestView;
import com.flowzati.archone.outbound.process.application.result.HandoverManifestView.ManifestShipment;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * @param deliveryMethod {@code CARRIER}、{@code OWN_FLEET} 或 {@code OWNER_PICKUP}
 * @param carrierId 哪一家物流商；自己的車與貨主自取為 {@code null}
 * @param handedOverAt 交接時間；還沒確認交接為 {@code null}
 * @param receiverName 簽收的人；還沒確認交接，或物流商的車沒有填，為 {@code null}
 * @param cartonCount 這班車共幾箱
 */
public record HandoverManifestResponse(
        UUID loadId,
        UUID facilityId,
        String deliveryMethod,
        UUID carrierId,
        String dockDoorCode,
        Instant plannedDepartureAt,
        Instant loadingClosedAt,
        Instant handedOverAt,
        String receiverName,
        int cartonCount,
        List<ManifestShipmentResponse> shipments) {

    public static HandoverManifestResponse from(HandoverManifestView manifest) {
        return new HandoverManifestResponse(
                manifest.loadId(),
                manifest.facilityId(),
                manifest.deliveryMethod().name(),
                manifest.carrierId(),
                manifest.dockDoorCode(),
                manifest.plannedDepartureAt(),
                manifest.loadingClosedAt(),
                manifest.handedOverAt(),
                manifest.receiverName(),
                manifest.shipments().stream()
                        .mapToInt(shipment -> shipment.cartons().size())
                        .sum(),
                manifest.shipments().stream()
                        .map(ManifestShipmentResponse::from)
                        .toList());
    }

    public record ManifestShipmentResponse(
            UUID shipmentId,
            String externalOrderNo,
            UUID ownerId,
            String shipToZone,
            String shipToAddress,
            List<ManifestCartonResponse> cartons) {

        static ManifestShipmentResponse from(ManifestShipment shipment) {
            return new ManifestShipmentResponse(
                    shipment.shipmentId(),
                    shipment.externalOrderNo(),
                    shipment.ownerId(),
                    shipment.shipToZone(),
                    shipment.shipToAddress(),
                    shipment.cartons().stream()
                            .map(carton -> new ManifestCartonResponse(
                                    carton.cartonNo(), carton.trackingNo(), carton.weightGrams()))
                            .toList());
        }
    }

    public record ManifestCartonResponse(String cartonNo, String trackingNo, Integer weightGrams) {}
}
