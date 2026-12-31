package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.process.application.result.OutboundLoadView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * @param deliveryMethod {@code CARRIER}、{@code OWN_FLEET} 或 {@code OWNER_PICKUP}
 * @param carrierId 哪一家物流商；自己的車與貨主自取為 {@code null}
 * @param status {@code OPEN} 或 {@code LOADING_CLOSED}；交接或取消的班車不列出
 * @param loadingClosedAt 停止加箱的時間；還沒停止為 {@code null}
 * @param openedBy 開這班車的人；沒有登入功能的部署為 {@code null}
 * @param shipments 依出貨期限排序；已取消、門口與車上也沒有箱子的單不列出
 */
public record OutboundLoadResponse(
        UUID loadId,
        String deliveryMethod,
        UUID carrierId,
        UUID dockDoorId,
        String dockDoorCode,
        Instant plannedDepartureAt,
        Instant openedAt,
        UUID openedBy,
        String status,
        Instant loadingClosedAt,
        List<LoadShipmentResponse> shipments) {

    public static OutboundLoadResponse from(OutboundLoadView load) {
        return new OutboundLoadResponse(
                load.loadId(),
                load.deliveryMethod().name(),
                load.carrierId(),
                load.dockDoorId(),
                load.dockDoorCode(),
                load.plannedDepartureAt(),
                load.openedAt(),
                load.openedBy(),
                load.status().name(),
                load.loadingClosedAt(),
                load.shipments().stream().map(LoadShipmentResponse::from).toList());
    }

    /**
     * @param progress {@code NOT_PACKED}、{@code NOT_AT_DOOR}、{@code AT_DOOR}、{@code LOADED} 或 {@code CANCELLED}
     * @param stagingRequired 這張單要不要集貨；還沒放行為 {@code null}
     * @param cartonCount 還在的箱子共幾箱
     * @param cartonsAtDoor 其中幾箱在這班車現在的門口，還沒上車
     * @param cartonsLoaded 其中幾箱在車上；取消的單也算，因為要搬下來
     * @param occupiedDockDoorCodes 還沒上車的箱子目前放在哪些門口，包含換門前的舊門口
     */
    public record LoadShipmentResponse(
            UUID shipmentId,
            UUID orderId,
            String externalOrderNo,
            UUID ownerId,
            String status,
            String progress,
            Instant dispatchBy,
            Boolean stagingRequired,
            int cartonCount,
            int cartonsAtDoor,
            int cartonsLoaded,
            List<String> occupiedDockDoorCodes) {

        static LoadShipmentResponse from(OutboundLoadView.LoadShipment shipment) {
            return new LoadShipmentResponse(
                    shipment.shipmentId(),
                    shipment.orderId(),
                    shipment.externalOrderNo(),
                    shipment.ownerId(),
                    shipment.status().name(),
                    shipment.progress().name(),
                    shipment.dispatchBy(),
                    shipment.stagingRequired(),
                    shipment.cartonCount(),
                    shipment.cartonsAtDoor(),
                    shipment.cartonsLoaded(),
                    shipment.occupiedDockDoorCodes());
        }
    }
}
