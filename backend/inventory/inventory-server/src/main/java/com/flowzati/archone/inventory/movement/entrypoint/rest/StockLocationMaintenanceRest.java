package com.flowzati.archone.inventory.movement.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.inventory.location.application.invocation.UpdateStockLocationCommand;
import com.flowzati.archone.inventory.location.application.usecase.ListStockLocationRecordsUsecase;
import com.flowzati.archone.inventory.location.application.usecase.UpdateStockLocationUsecase;
import com.flowzati.archone.inventory.location.entrypoint.rest.response.StockLocationResponse;
import com.flowzati.archone.inventory.movement.application.invocation.CreateStockLocationCommand;
import com.flowzati.archone.inventory.movement.application.usecase.CreateStockLocationUsecase;
import com.flowzati.archone.inventory.movement.entrypoint.rest.request.CreateStockLocationRequest;
import com.flowzati.archone.inventory.movement.entrypoint.rest.request.UpdateStockLocationRequest;
import com.flowzati.archone.inventory.movement.entrypoint.rest.response.StockLocationRecordResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 倉庫人員新增與修改儲位；每次都留下紀錄。 */
@RestController
@RequestMapping("/facilities/{facilityId}/locations")
public class StockLocationMaintenanceRest {

    private final CreateStockLocationUsecase createStockLocationUsecase;
    private final UpdateStockLocationUsecase updateStockLocationUsecase;
    private final ListStockLocationRecordsUsecase listStockLocationRecordsUsecase;
    private final CurrentUserAccess currentUserAccess;

    public StockLocationMaintenanceRest(
            CreateStockLocationUsecase createStockLocationUsecase,
            UpdateStockLocationUsecase updateStockLocationUsecase,
            ListStockLocationRecordsUsecase listStockLocationRecordsUsecase,
            CurrentUserAccess currentUserAccess) {
        this.createStockLocationUsecase = createStockLocationUsecase;
        this.updateStockLocationUsecase = updateStockLocationUsecase;
        this.listStockLocationRecordsUsecase = listStockLocationRecordsUsecase;
        this.currentUserAccess = currentUserAccess;
    }

    @PostMapping
    public StockLocationResponse create(
            @PathVariable(name = "facilityId") UUID facilityId,
            @Valid @RequestBody CreateStockLocationRequest request) {
        return StockLocationResponse.from(createStockLocationUsecase.create(
                new CreateStockLocationCommand(facilityId, userId(), request.code(), request.name())));
    }

    @PutMapping("/{locationId}")
    public StockLocationResponse update(
            @PathVariable(name = "facilityId") UUID facilityId,
            @PathVariable(name = "locationId") UUID locationId,
            @Valid @RequestBody UpdateStockLocationRequest request) {
        return StockLocationResponse.from(updateStockLocationUsecase.update(new UpdateStockLocationCommand(
                facilityId, locationId, userId(), request.code(), request.name(), request.reason())));
    }

    /** 由新到舊。 */
    @GetMapping("/{locationId}/records")
    public List<StockLocationRecordResponse> listRecords(
            @PathVariable(name = "facilityId") UUID facilityId, @PathVariable(name = "locationId") UUID locationId) {
        return listStockLocationRecordsUsecase.listByLocation(facilityId, locationId).stream()
                .map(StockLocationRecordResponse::from)
                .toList();
    }

    private UUID userId() {
        return currentUserAccess.userId().orElse(null);
    }
}
