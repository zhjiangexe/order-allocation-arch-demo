package com.flowzati.archone.outbound.process.entrypoint.rest.response;

import com.flowzati.archone.outbound.process.application.result.CartonStagingView;
import java.time.Instant;
import java.util.UUID;

/**
 * @param sequenceNo 第幾箱
 * @param cartonCount 這張單共幾箱
 * @param dockDoorId 這班車的門口，箱子要放到這裡
 * @param currentDockDoorId 箱子目前在哪個門口；還沒集貨為 {@code null}
 * @param cartonsAtDoor 整張單已經有幾箱在這班車的門口
 * @param allAtDoor 整張單的箱子都到門口了
 */
public record CartonStagingResponse(
        String cartonNo,
        int sequenceNo,
        int cartonCount,
        UUID shipmentId,
        String externalOrderNo,
        UUID ownerId,
        UUID loadId,
        String deliveryMethod,
        UUID carrierId,
        Instant plannedDepartureAt,
        UUID dockDoorId,
        UUID currentDockDoorId,
        int cartonsAtDoor,
        boolean allAtDoor) {

    public static CartonStagingResponse from(CartonStagingView view) {
        return new CartonStagingResponse(
                view.cartonNo(),
                view.sequenceNo(),
                view.cartonCount(),
                view.shipmentId(),
                view.externalOrderNo(),
                view.ownerId(),
                view.loadId(),
                view.deliveryMethod().name(),
                view.carrierId(),
                view.plannedDepartureAt(),
                view.dockDoorId(),
                view.currentDockDoorId(),
                view.cartonsAtDoor(),
                view.allAtDoor());
    }
}
