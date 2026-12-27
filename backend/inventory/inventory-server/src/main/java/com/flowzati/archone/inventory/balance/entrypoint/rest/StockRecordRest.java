package com.flowzati.archone.inventory.balance.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.inventory.balance.application.invocation.ListStockRecordsQuery;
import com.flowzati.archone.inventory.balance.application.usecase.ListStockRecordsUsecase;
import com.flowzati.archone.inventory.balance.entrypoint.rest.response.StockRecordResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 庫存異動紀錄：收貨、出貨與更正，新的在前。 */
@RestController
@RequestMapping("/stock-records")
public class StockRecordRest {

    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 200;

    private final ListStockRecordsUsecase listStockRecordsUsecase;
    private final CurrentUserAccess currentUserAccess;

    public StockRecordRest(ListStockRecordsUsecase listStockRecordsUsecase, CurrentUserAccess currentUserAccess) {
        this.listStockRecordsUsecase = listStockRecordsUsecase;
        this.currentUserAccess = currentUserAccess;
    }

    @GetMapping
    public List<StockRecordResponse> list(
            @RequestParam(name = "facilityId") UUID facilityId,
            @RequestParam(name = "ownerId", required = false) UUID ownerId,
            @RequestParam(name = "limit", defaultValue = "" + DEFAULT_LIMIT) int limit) {
        if (limit <= 0 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("limit must be between 1 and " + MAX_LIMIT);
        }
        return listStockRecordsUsecase
                .list(new ListStockRecordsQuery(
                        currentUserAccess.accessibleOwners().narrowTo(ownerId), facilityId, limit))
                .stream()
                .map(StockRecordResponse::from)
                .toList();
    }
}
