package com.flowzati.archone.logisticsdata.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.logisticsdata.application.invocation.CreateFacilityCommand;
import com.flowzati.archone.logisticsdata.application.invocation.UpdateFacilityCommand;
import com.flowzati.archone.logisticsdata.application.usecase.CreateFacilityUsecase;
import com.flowzati.archone.logisticsdata.application.usecase.ListFacilitiesUsecase;
import com.flowzati.archone.logisticsdata.application.usecase.ListFacilityRecordsUsecase;
import com.flowzati.archone.logisticsdata.application.usecase.UpdateFacilityUsecase;
import com.flowzati.archone.logisticsdata.entrypoint.rest.request.CreateFacilityRequest;
import com.flowzati.archone.logisticsdata.entrypoint.rest.request.UpdateFacilityRequest;
import com.flowzati.archone.logisticsdata.entrypoint.rest.response.FacilityRecordResponse;
import com.flowzati.archone.logisticsdata.entrypoint.rest.response.FacilityResponse;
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

/** 倉庫人員新增與修改倉庫；每次都留下紀錄。儲位由 Inventory 維護。 */
@RestController
@RequestMapping("/facilities")
public class FacilityMaintenanceRest {

    private final ListFacilitiesUsecase listFacilitiesUsecase;
    private final CreateFacilityUsecase createFacilityUsecase;
    private final UpdateFacilityUsecase updateFacilityUsecase;
    private final ListFacilityRecordsUsecase listFacilityRecordsUsecase;
    private final CurrentUserAccess currentUserAccess;

    public FacilityMaintenanceRest(
            ListFacilitiesUsecase listFacilitiesUsecase,
            CreateFacilityUsecase createFacilityUsecase,
            UpdateFacilityUsecase updateFacilityUsecase,
            ListFacilityRecordsUsecase listFacilityRecordsUsecase,
            CurrentUserAccess currentUserAccess) {
        this.listFacilitiesUsecase = listFacilitiesUsecase;
        this.createFacilityUsecase = createFacilityUsecase;
        this.updateFacilityUsecase = updateFacilityUsecase;
        this.listFacilityRecordsUsecase = listFacilityRecordsUsecase;
        this.currentUserAccess = currentUserAccess;
    }

    /** 全部倉庫，包含還沒有分配給任何貨主的。 */
    @GetMapping
    public List<FacilityResponse> list() {
        return listFacilitiesUsecase.list().stream().map(FacilityResponse::from).toList();
    }

    @PostMapping
    public FacilityResponse create(@Valid @RequestBody CreateFacilityRequest request) {
        return FacilityResponse.from(
                createFacilityUsecase.create(new CreateFacilityCommand(userId(), request.code(), request.name())));
    }

    @PutMapping("/{facilityId}")
    public FacilityResponse update(
            @PathVariable(name = "facilityId") UUID facilityId, @Valid @RequestBody UpdateFacilityRequest request) {
        return FacilityResponse.from(updateFacilityUsecase.update(
                new UpdateFacilityCommand(facilityId, userId(), request.code(), request.name(), request.reason())));
    }

    /** 由新到舊。 */
    @GetMapping("/{facilityId}/records")
    public List<FacilityRecordResponse> listRecords(@PathVariable(name = "facilityId") UUID facilityId) {
        return listFacilityRecordsUsecase.listByFacility(facilityId).stream()
                .map(FacilityRecordResponse::from)
                .toList();
    }

    private UUID userId() {
        return currentUserAccess.userId().orElse(null);
    }
}
