package com.flowzati.archone.inventory.allocation.entrypoint.temporal;

import com.flowzati.archone.foundation.simulation.SimulationUtil;
import com.flowzati.archone.inventory.allocation.application.invocation.AllocateOrderCommand;
import com.flowzati.archone.inventory.allocation.application.invocation.AssignStockLocationsCommand;
import com.flowzati.archone.inventory.allocation.application.invocation.UnassignStockLocationsCommand;
import com.flowzati.archone.inventory.allocation.application.result.StockLocationAssignment;
import com.flowzati.archone.inventory.allocation.application.result.StockOperationAssignmentResult;
import com.flowzati.archone.inventory.allocation.application.usecase.AllocateOrderUsecase;
import com.flowzati.archone.inventory.allocation.application.usecase.AssignStockLocationsUsecase;
import com.flowzati.archone.inventory.allocation.application.usecase.UnassignStockLocationsUsecase;
import com.flowzati.archone.orchestration.contract.activity.inventory.AssignStockLocationsActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inventory.AssignStockLocationsActivityResult;
import com.flowzati.archone.orchestration.contract.activity.inventory.AssignStockLocationsActivityStatus;
import com.flowzati.archone.orchestration.contract.activity.inventory.AssignedStockMove;
import com.flowzati.archone.orchestration.contract.activity.inventory.InventoryAllocationActivities;
import com.flowzati.archone.orchestration.contract.activity.inventory.RequestAllocationActivityInput;
import com.flowzati.archone.orchestration.contract.activity.inventory.UnassignStockLocationsActivityInput;
import com.flowzati.archone.support.spring.orchestration.EnabledInTemporalMode;
import java.util.Arrays;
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
    private final UnassignStockLocationsUsecase unassignStockLocationsUsecase;

    public TemporalInventoryAllocationActivitiesAdapter(
            AllocateOrderUsecase allocateOrderUsecase,
            AssignStockLocationsUsecase assignStockLocationsUsecase,
            UnassignStockLocationsUsecase unassignStockLocationsUsecase) {
        this.allocateOrderUsecase = allocateOrderUsecase;
        this.assignStockLocationsUsecase = assignStockLocationsUsecase;
        this.unassignStockLocationsUsecase = unassignStockLocationsUsecase;
    }

    @Override
    public void requestAllocation(RequestAllocationActivityInput input) {
        // Temporal 與事件模式共用同一個 Inventory application flow。
        SimulationUtil.sleep(3_000);
        allocateOrderUsecase.execute(new AllocateOrderCommand(input.orderId()));
    }

    @Override
    public AssignStockLocationsActivityResult assignStockLocations(AssignStockLocationsActivityInput input) {
        // 流程自己記得這份結果屬於哪一次放行，所以不需要請 Inventory 帶回。
        StockLocationAssignment result =
                assignStockLocationsUsecase.execute(new AssignStockLocationsCommand(input.stockOperationId(), null));
        return new AssignStockLocationsActivityResult(
                AssignStockLocationsActivityStatus.valueOf(result.outcome().name()),
                result.assignment().map(assignment -> moves(assignment)).orElse(List.of()));
    }

    @Override
    public void unassignStockLocations(UnassignStockLocationsActivityInput input) {
        unassignStockLocationsUsecase.execute(new UnassignStockLocationsCommand(input.stockOperationId()));
    }

    /** 同一儲位同一個效期的不同批合成一筆：揀貨只需要知道去哪個儲位拿哪個效期、拿多少。 */
    private static List<AssignedStockMove> moves(StockOperationAssignmentResult assignment) {
        return assignment.moves().stream()
                .flatMap(move -> move.moveLines().stream()
                        .collect(Collectors.toMap(
                                line -> Arrays.asList(line.locationId(), line.expiryDate()),
                                line -> new AssignedStockMove(
                                        UUID.fromString(move.sourceLineId()),
                                        move.moveId(),
                                        move.skuCode(),
                                        line.locationId(),
                                        line.quantity(),
                                        line.expiryDate(),
                                        line.mixedExpiry()),
                                AssignedStockMove::plus,
                                LinkedHashMap::new))
                        .values()
                        .stream())
                .toList();
    }
}
