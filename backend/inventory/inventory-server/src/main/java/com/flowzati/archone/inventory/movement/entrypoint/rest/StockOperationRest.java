package com.flowzati.archone.inventory.movement.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.inventory.movement.application.usecase.ListConfirmedStockOperationsUsecase;
import com.flowzati.archone.inventory.movement.entrypoint.rest.response.StockOperationResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Read-only warehouse operation queue; commands remain event- or workflow-driven. */
@RestController
@RequestMapping("/stock-operations")
public class StockOperationRest {

    private static final int DEFAULT_LIMIT = 100;
    private static final int MAX_LIMIT = 200;

    private final ListConfirmedStockOperationsUsecase listConfirmedStockOperationsUsecase;
    private final CurrentUserAccess currentUserAccess;

    public StockOperationRest(
            ListConfirmedStockOperationsUsecase listConfirmedStockOperationsUsecase,
            CurrentUserAccess currentUserAccess) {
        this.listConfirmedStockOperationsUsecase = listConfirmedStockOperationsUsecase;
        this.currentUserAccess = currentUserAccess;
    }

    @GetMapping
    public List<StockOperationResponse> list(
            @RequestParam(name = "state", defaultValue = "CONFIRMED") String state,
            @RequestParam(name = "limit", defaultValue = "" + DEFAULT_LIMIT) int limit,
            @RequestParam(name = "ownerId", required = false) UUID ownerId) {
        if (!"CONFIRMED".equalsIgnoreCase(state)) {
            throw new IllegalArgumentException("Only CONFIRMED stock operations can be listed");
        }
        if (limit <= 0 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("limit must be between 1 and " + MAX_LIMIT);
        }
        return listConfirmedStockOperationsUsecase
                .list(currentUserAccess.accessibleOwners().narrowTo(ownerId), limit)
                .stream()
                .map(StockOperationResponse::from)
                .toList();
    }
}
