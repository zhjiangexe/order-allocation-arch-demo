package com.flowzati.archone.inventory.allocation.entrypoint.temporal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.inventory.allocation.application.enums.StockAssignmentOutcome;
import com.flowzati.archone.inventory.allocation.application.invocation.AllocateOrderCommand;
import com.flowzati.archone.inventory.allocation.application.invocation.AssignStockLocationsCommand;
import com.flowzati.archone.inventory.allocation.application.invocation.UnassignStockLocationsCommand;
import com.flowzati.archone.inventory.allocation.application.result.AssignedMove;
import com.flowzati.archone.inventory.allocation.application.result.AssignedMoveLine;
import com.flowzati.archone.inventory.allocation.application.result.StockLocationAssignment;
import com.flowzati.archone.inventory.allocation.application.result.StockOperationAssignmentResult;
import com.flowzati.archone.inventory.allocation.application.usecase.AllocateOrderUsecase;
import com.flowzati.archone.inventory.allocation.application.usecase.AssignStockLocationsUsecase;
import com.flowzati.archone.inventory.allocation.application.usecase.UnassignStockLocationsUsecase;
import com.flowzati.archone.orchestration.contract.activity.inventory.AssignStockLocationsActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inventory.AssignStockLocationsActivityStatus;
import com.flowzati.archone.orchestration.contract.activity.inventory.AssignedStockMove;
import com.flowzati.archone.orchestration.contract.activity.inventory.RequestAllocationActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inventory.UnassignStockLocationsActivityInput;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class TemporalInventoryAllocationActivitiesAdapterTest {

    private static final UUID OPERATION_ID = new UUID(0, 1);

    private final AllocateOrderUsecase allocateOrderUsecase = mock(AllocateOrderUsecase.class);
    private final AssignStockLocationsUsecase assignStockLocationsUsecase = mock(AssignStockLocationsUsecase.class);
    private final UnassignStockLocationsUsecase unassignStockLocationsUsecase =
            mock(UnassignStockLocationsUsecase.class);
    private final TemporalInventoryAllocationActivitiesAdapter activities =
            new TemporalInventoryAllocationActivitiesAdapter(
                    allocateOrderUsecase, assignStockLocationsUsecase, unassignStockLocationsUsecase);

    @Test
    void mapsUnassignInputToTheUnassignCommand() {
        activities.unassignStockLocations(new UnassignStockLocationsActivityInput("process-1", OPERATION_ID));

        verify(unassignStockLocationsUsecase).execute(new UnassignStockLocationsCommand(OPERATION_ID));
    }

    @Test
    void mapsWorkflowInputToAllocationCommand() {
        UUID orderId = IdGenerator.nextId();
        Instant occurredAt = Instant.parse("2026-08-19T10:00:00Z");

        activities.requestAllocation(new RequestAllocationActivityInput("process-1", orderId, occurredAt));

        verify(allocateOrderUsecase).execute(new AllocateOrderCommand(orderId));
    }

    private static final LocalDate MARCH = LocalDate.of(2027, 3, 1);
    private static final LocalDate JUNE = LocalDate.of(2027, 6, 1);

    @Test
    void mergesBatchesOfTheSameExpiryDateInTheSameLocation() {
        UUID lineId = new UUID(0, 2);
        UUID moveId = new UUID(0, 3);
        UUID locationA = new UUID(0, 4);
        UUID locationB = new UUID(0, 5);
        StockOperationAssignmentResult assignment = mock(StockOperationAssignmentResult.class);
        when(assignment.moves())
                .thenReturn(List.of(new AssignedMove(
                        moveId,
                        lineId.toString(),
                        1,
                        "SKU-1",
                        11,
                        List.of(
                                new AssignedMoveLine(new UUID(0, 11), locationA, 1),
                                new AssignedMoveLine(new UUID(0, 12), locationB, 2, MARCH, false),
                                new AssignedMoveLine(new UUID(0, 13), locationA, 3),
                                new AssignedMoveLine(new UUID(0, 14), locationB, 1, MARCH, true),
                                new AssignedMoveLine(new UUID(0, 15), locationB, 4, JUNE, true)))));
        when(assignStockLocationsUsecase.execute(new AssignStockLocationsCommand(OPERATION_ID, null)))
                .thenReturn(StockLocationAssignment.assigned(assignment));

        var result = activities.assignStockLocations(new AssignStockLocationsActivityInput("process-1", OPERATION_ID));

        assertThat(result.status()).isEqualTo(AssignStockLocationsActivityStatus.ASSIGNED);
        assertThat(result.moves())
                .containsExactly(
                        new AssignedStockMove(lineId, moveId, "SKU-1", locationA, 4),
                        new AssignedStockMove(lineId, moveId, "SKU-1", locationB, 3, MARCH, true),
                        new AssignedStockMove(lineId, moveId, "SKU-1", locationB, 4, JUNE, true));
    }

    @ParameterizedTest
    @EnumSource(
            value = StockAssignmentOutcome.class,
            names = {"WAITING_FOR_STOCK", "CLOSED"})
    void returnsTheOutcomeWithoutMoves(StockAssignmentOutcome outcome) {
        when(assignStockLocationsUsecase.execute(new AssignStockLocationsCommand(OPERATION_ID, null)))
                .thenReturn(StockLocationAssignment.without(outcome));

        var result = activities.assignStockLocations(new AssignStockLocationsActivityInput("process-1", OPERATION_ID));

        assertThat(result.status().name()).isEqualTo(outcome.name());
        assertThat(result.moves()).isEmpty();
    }
}
