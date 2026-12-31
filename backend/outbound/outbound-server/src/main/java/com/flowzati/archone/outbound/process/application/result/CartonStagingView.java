package com.flowzati.archone.outbound.process.application.result;

import com.flowzati.archone.outbound.loading.domain.aggregate.OutboundLoad;
import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.shipment.domain.aggregate.Shipment;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 掃到的這個箱子要放到哪裡，以及整張單到了幾箱。
 *
 * @param sequenceNo 第幾箱
 * @param cartonCount 這張單共幾箱
 * @param dockDoorId 這班車的門口，箱子要放到這裡
 * @param currentDockDoorId 箱子目前在哪個門口；還沒集貨為 {@code null}
 * @param cartonsAtDoor 整張單已經有幾箱在這班車的門口，上車的也算
 */
public record CartonStagingView(
        String cartonNo,
        int sequenceNo,
        int cartonCount,
        UUID shipmentId,
        String externalOrderNo,
        UUID ownerId,
        UUID loadId,
        DeliveryMethod deliveryMethod,
        UUID carrierId,
        Instant plannedDepartureAt,
        UUID dockDoorId,
        UUID currentDockDoorId,
        int cartonsAtDoor) {

    /** @param packedCartons 這張單還在的箱子，依箱號排序 */
    public static CartonStagingView from(
            Shipment shipment, OutboundLoad load, List<Carton> packedCartons, Carton carton) {
        UUID dockDoorId = load.details().dockDoorId();
        return new CartonStagingView(
                carton.cartonNo(),
                packedCartons.indexOf(carton) + 1,
                packedCartons.size(),
                shipment.id(),
                shipment.externalOrderNo(),
                shipment.ownerId(),
                load.id(),
                load.deliveryMethod(),
                load.carrierId(),
                load.details().plannedDepartureAt(),
                dockDoorId,
                carton.dockDoorId(),
                (int) packedCartons.stream()
                        .filter(candidate -> candidate.isLoaded() || dockDoorId.equals(candidate.dockDoorId()))
                        .count());
    }

    /** 整張單的箱子都到門口了。 */
    public boolean allAtDoor() {
        return cartonsAtDoor == cartonCount;
    }
}
