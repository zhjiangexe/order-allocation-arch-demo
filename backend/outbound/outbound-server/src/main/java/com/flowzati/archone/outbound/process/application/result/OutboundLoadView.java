package com.flowzati.archone.outbound.process.application.result;

import com.flowzati.archone.outbound.loading.domain.enums.OutboundLoadStatus;
import com.flowzati.archone.outbound.process.application.enums.LoadShipmentProgress;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 一班車與它要載走的出貨單。
 *
 * @param carrierId 哪一家物流商；自己的車與貨主自取為 {@code null}
 * @param status {@code OPEN} 或 {@code LOADING_CLOSED}；交接或取消的班車不列出
 * @param loadingClosedAt 停止加箱的時間；還沒停止為 {@code null}
 * @param openedBy 開這班車的人；沒有登入功能的部署為 {@code null}
 * @param shipments 依出貨期限排序；已取消、門口與車上也沒有箱子的單不列出
 */
public record OutboundLoadView(
        UUID loadId,
        UUID facilityId,
        DeliveryMethod deliveryMethod,
        UUID carrierId,
        UUID dockDoorId,
        String dockDoorCode,
        Instant plannedDepartureAt,
        Instant openedAt,
        UUID openedBy,
        OutboundLoadStatus status,
        Instant loadingClosedAt,
        List<LoadShipment> shipments) {

    public OutboundLoadView {
        shipments = List.copyOf(shipments);
    }

    public OutboundLoadView withShipments(List<LoadShipment> shipments) {
        return new OutboundLoadView(
                loadId,
                facilityId,
                deliveryMethod,
                carrierId,
                dockDoorId,
                dockDoorCode,
                plannedDepartureAt,
                openedAt,
                openedBy,
                status,
                loadingClosedAt,
                shipments);
    }

    /**
     * @param stagingRequired 這張單要不要集貨；放行時才決定，還沒放行為 {@code null}
     * @param cartonCount 還在的箱子共幾箱
     * @param cartonsAtDoor 其中幾箱在這班車現在的門口，還沒上車
     * @param cartonsLoaded 其中幾箱在車上；取消的單也算，因為要搬下來
     * @param occupiedDockDoorCodes 還沒上車的箱子目前放在哪些門口，包含換門前的舊門口
     */
    public record LoadShipment(
            UUID shipmentId,
            UUID orderId,
            String externalOrderNo,
            UUID ownerId,
            ShipmentStatus status,
            Instant dispatchBy,
            Boolean stagingRequired,
            int cartonCount,
            int cartonsAtDoor,
            int cartonsLoaded,
            List<String> occupiedDockDoorCodes) {

        public LoadShipment {
            occupiedDockDoorCodes = List.copyOf(occupiedDockDoorCodes);
        }

        public LoadShipmentProgress progress() {
            return switch (status) {
                case CANCELLING, CANCELLED -> LoadShipmentProgress.CANCELLED;
                case PACKED, STAGED -> {
                    if (cartonsLoaded == cartonCount) {
                        yield LoadShipmentProgress.LOADED;
                    }
                    yield Boolean.FALSE.equals(stagingRequired) || cartonsAtDoor + cartonsLoaded == cartonCount
                            ? LoadShipmentProgress.AT_DOOR
                            : LoadShipmentProgress.NOT_AT_DOOR;
                }
                case HANDED_OVER_TO_CARRIER -> LoadShipmentProgress.LOADED;
                default -> LoadShipmentProgress.NOT_PACKED;
            };
        }

        /** 還需要有人處理：取消的單只有箱子還在門口或車上時才需要。 */
        public boolean needsAttention() {
            return progress() != LoadShipmentProgress.CANCELLED
                    || cartonsLoaded > 0
                    || !occupiedDockDoorCodes.isEmpty();
        }
    }
}
