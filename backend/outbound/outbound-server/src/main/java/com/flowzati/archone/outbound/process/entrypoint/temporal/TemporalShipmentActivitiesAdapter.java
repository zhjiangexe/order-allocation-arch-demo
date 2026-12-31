package com.flowzati.archone.outbound.process.entrypoint.temporal;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.simulation.SimulationUtil;
import com.flowzati.archone.orchestration.contract.activity.outbound.CancelShipmentActivityInput;
import com.flowzati.archone.orchestration.contract.activity.outbound.CancelShipmentActivityStatus;
import com.flowzati.archone.orchestration.contract.activity.outbound.CreatePickingWorkActivityInput;
import com.flowzati.archone.orchestration.contract.activity.outbound.HoldShipmentForStockActivityInput;
import com.flowzati.archone.orchestration.contract.activity.outbound.ReleaseToWarehouseActivityInput;
import com.flowzati.archone.orchestration.contract.activity.outbound.ReleaseToWarehouseActivityResult;
import com.flowzati.archone.orchestration.contract.activity.outbound.ShipmentActivities;
import com.flowzati.archone.outbound.process.application.invocation.CreatePickingWorkCommand;
import com.flowzati.archone.outbound.process.application.usecase.CreatePickingWorkUsecase;
import com.flowzati.archone.outbound.shipment.application.invocation.CancelShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.CreateShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.HoldShipmentForStockCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.MovementLine;
import com.flowzati.archone.outbound.shipment.application.result.CreateShipmentResult;
import com.flowzati.archone.outbound.shipment.application.usecase.CancelShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.CreateShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.HoldShipmentForStockUsecase;
import com.flowzati.archone.outbound.shipment.domain.enums.CancelShipmentStatus;
import com.flowzati.archone.support.spring.orchestration.EnabledInTemporalMode;
import org.springframework.stereotype.Component;

/** Temporal Shipment Activity contract 到 Outbound Shipment application use cases 的 inbound adapter。 */
@Component
@EnabledInTemporalMode
public final class TemporalShipmentActivitiesAdapter implements ShipmentActivities {

    private final CreateShipmentUsecase createShipmentUsecase;
    private final CreatePickingWorkUsecase createPickingWorkUsecase;
    private final HoldShipmentForStockUsecase holdShipmentForStockUsecase;
    private final CancelShipmentUsecase cancelShipmentUsecase;

    public TemporalShipmentActivitiesAdapter(
            CreateShipmentUsecase createShipmentUsecase,
            CreatePickingWorkUsecase createPickingWorkUsecase,
            HoldShipmentForStockUsecase holdShipmentForStockUsecase,
            CancelShipmentUsecase cancelShipmentUsecase) {
        this.createShipmentUsecase = createShipmentUsecase;
        this.createPickingWorkUsecase = createPickingWorkUsecase;
        this.holdShipmentForStockUsecase = holdShipmentForStockUsecase;
        this.cancelShipmentUsecase = cancelShipmentUsecase;
    }

    @Override
    public ReleaseToWarehouseActivityResult releaseToWarehouse(ReleaseToWarehouseActivityInput input) {
        var reservation = input.reservation();
        SimulationUtil.sleep(3_000);
        CreateShipmentResult result = createShipmentUsecase.handle(new CreateShipmentCommand(
                IdGenerator.nextId(),
                reservation.stockOperationId(),
                reservation.orderId(),
                reservation.ownerId(),
                reservation.facilityId(),
                reservation.moves().stream()
                        .map(line ->
                                new MovementLine(line.orderLineId(), line.moveId(), line.skuCode(), line.quantity()))
                        .toList(),
                reservation.dispatchBy(),
                reservation.releasePriority(),
                reservation.reservedAt()));
        return new ReleaseToWarehouseActivityResult(result.shipmentId());
    }

    @Override
    public void createPickingWork(CreatePickingWorkActivityInput input) {
        createPickingWorkUsecase.execute(new CreatePickingWorkCommand(
                input.stockOperationId(),
                input.waveId(),
                input.moves().stream()
                        .map(move -> new CreatePickingWorkCommand.Pick(
                                move.orderLineId(),
                                move.moveId(),
                                move.skuCode(),
                                move.sourceLocationId(),
                                move.quantity(),
                                move.expiryDate(),
                                move.mixedExpiry()))
                        .toList()));
    }

    @Override
    public void holdShipmentForStock(HoldShipmentForStockActivityInput input) {
        holdShipmentForStockUsecase.execute(new HoldShipmentForStockCommand(input.stockOperationId()));
    }

    @Override
    public CancelShipmentActivityStatus requestShipmentCancellation(CancelShipmentActivityInput input) {
        SimulationUtil.sleep(3_000);
        CancelShipmentStatus status = cancelShipmentUsecase.handle(
                new CancelShipmentCommand(input.requestId(), input.shipmentId(), input.requestedAt(), input.reason()));
        return status == CancelShipmentStatus.REJECTED
                ? CancelShipmentActivityStatus.REJECTED
                : CancelShipmentActivityStatus.ACCEPTED;
    }
}
