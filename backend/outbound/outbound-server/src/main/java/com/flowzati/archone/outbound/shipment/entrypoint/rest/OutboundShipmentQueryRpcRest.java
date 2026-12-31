package com.flowzati.archone.outbound.shipment.entrypoint.rest;

import com.flowzati.archone.outbound.api.shipment.OutboundCartonLineView;
import com.flowzati.archone.outbound.api.shipment.OutboundCartonView;
import com.flowzati.archone.outbound.api.shipment.OutboundPickTaskView;
import com.flowzati.archone.outbound.api.shipment.OutboundShipmentLineView;
import com.flowzati.archone.outbound.api.shipment.OutboundShipmentLoadView;
import com.flowzati.archone.outbound.api.shipment.OutboundShipmentQueryApi;
import com.flowzati.archone.outbound.api.shipment.OutboundShipmentRecordView;
import com.flowzati.archone.outbound.api.shipment.OutboundShipmentView;
import com.flowzati.archone.outbound.shipment.application.result.ShipmentLoadView;
import com.flowzati.archone.outbound.shipment.application.result.ShipmentView;
import com.flowzati.archone.outbound.shipment.application.usecase.GetOrderShipmentsUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.ListOrderShipmentRecordsUsecase;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.RestController;

/** Local implementation of the Outbound shipment query contract; also exposes it to remote HTTP callers. */
@RestController
public class OutboundShipmentQueryRpcRest implements OutboundShipmentQueryApi {

    private final GetOrderShipmentsUsecase getOrderShipmentsUsecase;
    private final ListOrderShipmentRecordsUsecase listOrderShipmentRecordsUsecase;

    public OutboundShipmentQueryRpcRest(
            GetOrderShipmentsUsecase getOrderShipmentsUsecase,
            ListOrderShipmentRecordsUsecase listOrderShipmentRecordsUsecase) {
        this.getOrderShipmentsUsecase = getOrderShipmentsUsecase;
        this.listOrderShipmentRecordsUsecase = listOrderShipmentRecordsUsecase;
    }

    @Override
    public List<OutboundShipmentRecordView> findRecordsByOrderId(UUID orderId) {
        return listOrderShipmentRecordsUsecase.list(orderId).stream()
                .map(entry ->
                        new OutboundShipmentRecordView(entry.type().name(), entry.at(), entry.userId(), entry.reason()))
                .toList();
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
                                line.orderLineId(), line.moveId(), line.skuCode(), line.quantity()))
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
                                task.confirmedAt(),
                                task.pickedBy()))
                        .toList(),
                shipment.cartons().stream()
                        .map(carton -> new OutboundCartonView(
                                carton.cartonNo(),
                                carton.status(),
                                carton.trackingNo(),
                                carton.weightGrams(),
                                carton.lines().stream()
                                        .map(line -> new OutboundCartonLineView(line.skuCode(), line.quantity()))
                                        .toList()))
                        .toList(),
                shipment.load() == null ? null : toApiView(shipment.load()));
    }

    private static OutboundShipmentLoadView toApiView(ShipmentLoadView load) {
        return new OutboundShipmentLoadView(
                load.loadId(),
                load.status(),
                load.dockDoorCode(),
                load.plannedDepartureAt(),
                load.handedOverAt(),
                load.receiverName());
    }
}
