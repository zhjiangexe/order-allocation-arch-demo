package com.flowzati.archone.outbound.process.entrypoint.temporal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.orchestration.contract.activity.inventory.AssignedStockMove;
import com.flowzati.archone.orchestration.contract.activity.outbound.CancelShipmentActivityInput;
import com.flowzati.archone.orchestration.contract.activity.outbound.CancelShipmentActivityStatus;
import com.flowzati.archone.orchestration.contract.activity.outbound.CreatePickingWorkActivityInput;
import com.flowzati.archone.orchestration.contract.activity.outbound.HoldShipmentForStockActivityInput;
import com.flowzati.archone.orchestration.contract.activity.outbound.ReleaseToWarehouseActivityInput;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.ReservedStockMove;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.StockReservedInput;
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
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

class TemporalShipmentActivitiesAdapterTest {

    @ParameterizedTest
    @EnumSource(CancelShipmentStatus.class)
    void exposesRejectionAndAcknowledgesBothNewAndRepeatedAcceptedCommands(CancelShipmentStatus status) {
        when(cancelShipmentUsecase.handle(any())).thenReturn(status);

        var result = activities.requestShipmentCancellation(new CancelShipmentActivityInput(
                "process-1",
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                IdGenerator.nextId(),
                Instant.parse("2026-08-19T10:00:00Z"),
                "Customer request"));

        assertThat(result)
                .isEqualTo(
                        status == CancelShipmentStatus.REJECTED
                                ? CancelShipmentActivityStatus.REJECTED
                                : CancelShipmentActivityStatus.ACCEPTED);
    }

    private final CreateShipmentUsecase createShipmentUsecase = mock(CreateShipmentUsecase.class);
    private final CreatePickingWorkUsecase createPickingWorkUsecase = mock(CreatePickingWorkUsecase.class);
    private final HoldShipmentForStockUsecase holdShipmentForStockUsecase = mock(HoldShipmentForStockUsecase.class);
    private final CancelShipmentUsecase cancelShipmentUsecase = mock(CancelShipmentUsecase.class);
    private final TemporalShipmentActivitiesAdapter activities = new TemporalShipmentActivitiesAdapter(
            createShipmentUsecase, createPickingWorkUsecase, holdShipmentForStockUsecase, cancelShipmentUsecase);

    @Test
    void mapsReservedStockOperationToTheSharedCreateShipmentUsecase() {
        UUID returnedShipmentId = IdGenerator.nextId();
        UUID stockOperationId = IdGenerator.nextId();
        UUID orderId = IdGenerator.nextId();
        UUID ownerId = IdGenerator.nextId();
        UUID facilityId = IdGenerator.nextId();
        UUID moveId = IdGenerator.nextId();
        UUID orderLineId = IdGenerator.nextId();
        Instant reservedAt = Instant.parse("2026-08-19T10:00:00Z");
        var reservation = new StockReservedInput(
                stockOperationId,
                orderId,
                ownerId,
                facilityId,
                List.of(new ReservedStockMove(orderLineId, moveId, "SKU-1", 3)),
                reservedAt.plusSeconds(3600),
                80,
                reservedAt);
        when(createShipmentUsecase.handle(any())).thenReturn(new CreateShipmentResult(returnedShipmentId));

        var receipt = activities.releaseToWarehouse(new ReleaseToWarehouseActivityInput("process-1", reservation));

        assertThat(receipt.shipmentId()).isEqualTo(returnedShipmentId);
        ArgumentCaptor<CreateShipmentCommand> command = ArgumentCaptor.forClass(CreateShipmentCommand.class);
        verify(createShipmentUsecase).handle(command.capture());
        assertThat(command.getValue().shipmentId()).isNotNull();
        assertThat(command.getValue())
                .isEqualTo(new CreateShipmentCommand(
                        command.getValue().shipmentId(),
                        stockOperationId,
                        orderId,
                        ownerId,
                        facilityId,
                        List.of(new MovementLine(orderLineId, moveId, "SKU-1", 3)),
                        reservedAt.plusSeconds(3600),
                        80,
                        reservedAt));
    }

    @Test
    void mapsAssignedLocationsToPickingWork() {
        UUID stockOperationId = IdGenerator.nextId();
        UUID orderLineId = IdGenerator.nextId();
        UUID moveId = IdGenerator.nextId();
        UUID locationId = IdGenerator.nextId();
        UUID waveId = IdGenerator.nextId();

        activities.createPickingWork(new CreatePickingWorkActivityInput(
                "process-1",
                stockOperationId,
                waveId,
                List.of(new AssignedStockMove(
                        orderLineId, moveId, "SKU-1", locationId, 3, LocalDate.of(2027, 3, 1), true))));

        verify(createPickingWorkUsecase)
                .execute(new CreatePickingWorkCommand(
                        stockOperationId,
                        waveId,
                        List.of(new CreatePickingWorkCommand.Pick(
                                orderLineId, moveId, "SKU-1", locationId, 3, LocalDate.of(2027, 3, 1), true))));
    }

    @Test
    void holdsTheShipmentWhenStockIsShort() {
        UUID stockOperationId = IdGenerator.nextId();

        activities.holdShipmentForStock(new HoldShipmentForStockActivityInput("process-1", stockOperationId));

        verify(holdShipmentForStockUsecase).execute(new HoldShipmentForStockCommand(stockOperationId));
    }

    @Test
    void acknowledgesTheCommandWithoutExposingOutboundRecoveryState() {
        UUID requestId = IdGenerator.nextId();
        UUID shipmentId = IdGenerator.nextId();
        Instant requestedAt = Instant.parse("2026-08-19T10:00:00Z");
        when(cancelShipmentUsecase.handle(any())).thenReturn(CancelShipmentStatus.ACCEPTED);

        activities.requestShipmentCancellation(new CancelShipmentActivityInput(
                "process-1", requestId, IdGenerator.nextId(), shipmentId, requestedAt, "customer request"));

        verify(cancelShipmentUsecase)
                .handle(new CancelShipmentCommand(requestId, shipmentId, requestedAt, "customer request"));
    }
}
