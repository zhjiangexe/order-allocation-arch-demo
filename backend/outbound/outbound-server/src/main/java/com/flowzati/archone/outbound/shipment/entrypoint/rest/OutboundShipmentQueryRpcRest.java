package com.flowzati.archone.outbound.shipment.entrypoint.rest;

import com.flowzati.archone.outbound.api.shipment.OutboundPickTaskView;
import com.flowzati.archone.outbound.api.shipment.OutboundShipmentLineView;
import com.flowzati.archone.outbound.api.shipment.OutboundShipmentQueryApi;
import com.flowzati.archone.outbound.api.shipment.OutboundShipmentView;
import com.flowzati.archone.outbound.shipment.application.result.ShipmentView;
import com.flowzati.archone.outbound.shipment.application.usecase.GetOrderShipmentsUsecase;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.RestController;

/** Local implementation of the Outbound shipment query contract; also exposes it to remote HTTP callers. */
@RestController
public class OutboundShipmentQueryRpcRest implements OutboundShipmentQueryApi {

    private final GetOrderShipmentsUsecase getOrderShipmentsUsecase;

    public OutboundShipmentQueryRpcRest(GetOrderShipmentsUsecase getOrderShipmentsUsecase) {
        this.getOrderShipmentsUsecase = getOrderShipmentsUsecase;
    }

    @Override
    public List<OutboundShipmentView> findByOrderId(UUID orderId) {
        return getOrderShipmentsUsecase.query(orderId).stream()
                .map(OutboundShipmentQueryRpcRest::toApiView)
                .toList();
    }

    private static OutboundShipmentView toApiView(ShipmentView shipment) {
        return new OutboundShipmentView(
                shipment.shipmentId(),
                shipment.stockOperationId(),
                shipment.orderId(),
                shipment.ownerId(),
                shipment.facilityId(),
                shipment.status(),
                shipment.waveId(),
                shipment.createdAt(),
                shipment.dispatchBy(),
                shipment.releasePriority(),
                shipment.cancellationRequestId(),
                shipment.cancellationRequestedAt(),
                shipment.cancellationReason(),
                shipment.cancelledAt(),
                shipment.cancellationState(),
                shipment.lines().stream()
                        .map(line -> new OutboundShipmentLineView(
                                line.orderLineId(),
                                line.moveId(),
                                line.skuCode(),
                                line.sourceLocationId(),
                                line.quantity()))
                        .toList(),
                shipment.pickTasks().stream()
                        .map(task -> new OutboundPickTaskView(
                                task.pickTaskId(),
                                task.orderLineId(),
                                task.moveId(),
                                task.skuCode(),
                                task.sourceLocationId(),
                                task.requestedQuantity(),
                                task.pickedQuantity(),
                                task.status(),
                                task.confirmedAt()))
                        .toList());
    }
}
