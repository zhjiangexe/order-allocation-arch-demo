package com.flowzati.archone.inventory.allocation.entrypoint.temporal;

import com.flowzati.archone.foundation.simulation.SimulationUtil;
import com.flowzati.archone.inventory.allocation.application.invocation.AllocateOrderCommand;
import com.flowzati.archone.inventory.allocation.application.invocation.AssignStockLocationsCommand;
import com.flowzati.archone.inventory.allocation.application.result.AssignedMoveLine;
import com.flowzati.archone.inventory.allocation.application.result.StockLocationAssignment;
import com.flowzati.archone.inventory.allocation.application.result.StockOperationAssignmentResult;
import com.flowzati.archone.inventory.allocation.application.usecase.AllocateOrderUsecase;
import com.flowzati.archone.inventory.allocation.application.usecase.AssignStockLocationsUsecase;
import com.flowzati.archone.orchestration.contract.activity.inventory.AssignStockLocationsActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inventory.AssignStockLocationsActivityResult;
import com.flowzati.archone.orchestration.contract.activity.inventory.AssignStockLocationsActivityStatus;
import com.flowzati.archone.orchestration.contract.activity.inventory.AssignedStockMove;
import com.flowzati.archone.orchestration.contract.activity.inventory.InventoryAllocationActivities;
import com.flowzati.archone.orchestration.contract.activity.inventory.RequestAllocationActivityInput;
import com.flowzati.archone.support.spring.orchestration.EnabledInTemporalMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Temporal Inventory Allocation Activity contract 到 Allocation application use case 的 inbound adapter。 */
@Component
@EnabledInTemporalMode
public final class TemporalInventoryAllocationActivitiesAdapter implements InventoryAllocationActivities {

    private final AllocateOrderUsecase allocateOrderUsecase;
    private final AssignStockLocationsUsecase assignStockLocationsUsecase;

    public TemporalInventoryAllocationActivitiesAdapter(
            AllocateOrderUsecase allocateOrderUsecase, AssignStockLocationsUsecase assignStockLocationsUsecase) {
        this.allocateOrderUsecase = allocateOrderUsecase;
        this.assignStockLocationsUsecase = assignStockLocationsUsecase;
    }

    @Override
    public void requestAllocation(RequestAllocationActivityInput input) {
        // Temporal 與事件模式共用同一個 Inventory application flow。
        SimulationUtil.sleep(3_000);
        allocateOrderUsecase.execute(new AllocateOrderCommand(input.orderId()));
    }

    @Override
    public AssignStockLocationsActivityResult assignStockLocations(AssignStockLocationsActivityInput input) {
        StockLocationAssignment result =
                assignStockLocationsUsecase.execute(new AssignStockLocationsCommand(input.stockOperationId()));
        return new AssignStockLocationsActivityResult(
                AssignStockLocationsActivityStatus.valueOf(result.outcome().name()),
                result.assignment().map(assignment -> moves(assignment)).orElse(List.of()));
    }

    /** 同一儲位的不同批合成一筆：揀貨只需要知道去哪個儲位拿多少。 */
    private static List<AssignedStockMove> moves(StockOperationAssignmentResult assignment) {
        return assignment.moves().stream()
                .flatMap(move -> move.moveLines().stream()
                        .collect(Collectors.groupingBy(
                                AssignedMoveLine::locationId,
                                LinkedHashMap::new,
                                Collectors.summingInt(AssignedMoveLine::quantity)))
                        .entrySet()
                        .stream()
                        .map(pick -> new AssignedStockMove(
                                UUID.fromString(move.sourceLineId()),
                                move.moveId(),
                                move.skuCode(),
                                pick.getKey(),
                                pick.getValue())))
                .toList();
    }
}
