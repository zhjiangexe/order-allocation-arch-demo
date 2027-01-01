package com.flowzati.archone.inventory.movement.entrypoint.rest;

import com.flowzati.archone.inventory.api.operation.InventoryOperationQueryApi;
import com.flowzati.archone.inventory.api.operation.InventoryOperationRecordView;
import com.flowzati.archone.inventory.api.operation.InventoryOperationView;
import com.flowzati.archone.inventory.movement.application.result.StockMoveLineView;
import com.flowzati.archone.inventory.movement.application.result.StockMoveView;
import com.flowzati.archone.inventory.movement.application.result.StockOperationView;
import com.flowzati.archone.inventory.movement.application.usecase.GetPrimaryOrderStockOperationUsecase;
import com.flowzati.archone.inventory.movement.application.usecase.ListPrimaryOrderStockOperationRecordsUsecase;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class InventoryOperationQueryRpcRest implements InventoryOperationQueryApi {

    private final GetPrimaryOrderStockOperationUsecase getPrimaryOrderStockOperationUsecase;
    private final ListPrimaryOrderStockOperationRecordsUsecase listPrimaryOrderStockOperationRecordsUsecase;

    public InventoryOperationQueryRpcRest(
            GetPrimaryOrderStockOperationUsecase getPrimaryOrderStockOperationUsecase,
            ListPrimaryOrderStockOperationRecordsUsecase listPrimaryOrderStockOperationRecordsUsecase) {
        this.getPrimaryOrderStockOperationUsecase = getPrimaryOrderStockOperationUsecase;
        this.listPrimaryOrderStockOperationRecordsUsecase = listPrimaryOrderStockOperationRecordsUsecase;
    }

    @Override
    public List<InventoryOperationRecordView> findPrimaryOrderRecords(UUID orderId) {
        return listPrimaryOrderStockOperationRecordsUsecase.list(orderId).stream()
                .map(entry -> new InventoryOperationRecordView(
                        entry.type().name(),
                        entry.at(),
                        entry.userId(),
                        entry.lines().stream()
                                .map(line -> new InventoryOperationRecordView.Line(
                                        line.locationId(), line.skuCode(), line.quantity()))
                                .toList()))
                .toList();
    }

    @Override
    public InventoryOperationView findPrimaryOrder(UUID orderId) {
        return getPrimaryOrderStockOperationUsecase
                .get(orderId)
                .map(InventoryOperationQueryRpcRest::toView)
                .orElse(null);
    }

    private static InventoryOperationView toView(StockOperationView view) {
        return new InventoryOperationView(
                new InventoryOperationView.Source(
                        view.source().type().name(),
                        view.source().sourceId(),
                        view.source().operationUnitKey()),
                new InventoryOperationView.Operation(
                        view.operation().stockOperationId(),
                        view.operation().stockOperationTypeId(),
                        view.operation().direction().name(),
                        view.operation().ownerId(),
                        view.operation().fromLocationId(),
                        view.operation().toLocationId(),
                        view.operation().assignmentPolicy().name(),
                        view.operation().enqueuedAt(),
                        view.operation().dispatchBy(),
                        view.operation().releasePriority(),
                        view.operation().state().name()),
                view.moves().stream()
                        .map(InventoryOperationQueryRpcRest::toMove)
                        .toList());
    }

    private static InventoryOperationView.Move toMove(StockMoveView move) {
        return new InventoryOperationView.Move(
                move.moveId(),
                move.sourceLineId(),
                move.lineSequence(),
                move.skuCode(),
                move.quantity(),
                move.minRemainingDays(),
                move.state().name(),
                move.createdAt(),
                move.assignedAt(),
                move.moveLines().stream()
                        .map(InventoryOperationQueryRpcRest::toBatch)
                        .toList());
    }

    private static InventoryOperationView.Batch toBatch(StockMoveLineView line) {
        return new InventoryOperationView.Batch(
                line.stockQuantId(),
                line.locationId(),
                line.skuCode(),
                line.inDate(),
                line.expiryDate(),
                line.quantity());
    }
}
