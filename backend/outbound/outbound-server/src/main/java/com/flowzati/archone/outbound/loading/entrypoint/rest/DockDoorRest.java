package com.flowzati.archone.outbound.loading.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.outbound.loading.application.invocation.CreateDockDoorCommand;
import com.flowzati.archone.outbound.loading.application.invocation.UpdateDockDoorCommand;
import com.flowzati.archone.outbound.loading.application.usecase.CreateDockDoorUsecase;
import com.flowzati.archone.outbound.loading.application.usecase.ListDockDoorRecordsUsecase;
import com.flowzati.archone.outbound.loading.application.usecase.ListDockDoorsUsecase;
import com.flowzati.archone.outbound.loading.application.usecase.UpdateDockDoorUsecase;
import com.flowzati.archone.outbound.loading.domain.valueobject.DockDoorDetails;
import com.flowzati.archone.outbound.loading.entrypoint.rest.request.CreateDockDoorRequest;
import com.flowzati.archone.outbound.loading.entrypoint.rest.request.UpdateDockDoorRequest;
import com.flowzati.archone.outbound.loading.entrypoint.rest.response.DockDoorRecordResponse;
import com.flowzati.archone.outbound.loading.entrypoint.rest.response.DockDoorResponse;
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

/** 倉庫人員新增、修改與停用倉庫的門口；每次都留下紀錄。 */
@RestController
@RequestMapping("/facilities/{facilityId}/dock-doors")
public class DockDoorRest {

    private final ListDockDoorsUsecase listDockDoorsUsecase;
    private final CreateDockDoorUsecase createDockDoorUsecase;
    private final UpdateDockDoorUsecase updateDockDoorUsecase;
    private final ListDockDoorRecordsUsecase listDockDoorRecordsUsecase;
    private final CurrentUserAccess currentUserAccess;

    public DockDoorRest(
            ListDockDoorsUsecase listDockDoorsUsecase,
            CreateDockDoorUsecase createDockDoorUsecase,
            UpdateDockDoorUsecase updateDockDoorUsecase,
            ListDockDoorRecordsUsecase listDockDoorRecordsUsecase,
            CurrentUserAccess currentUserAccess) {
        this.listDockDoorsUsecase = listDockDoorsUsecase;
        this.createDockDoorUsecase = createDockDoorUsecase;
        this.updateDockDoorUsecase = updateDockDoorUsecase;
        this.listDockDoorRecordsUsecase = listDockDoorRecordsUsecase;
        this.currentUserAccess = currentUserAccess;
    }

    /** 這座倉庫的全部門口，包含已停用的，以代碼遞增排序。 */
    @GetMapping
    public List<DockDoorResponse> list(@PathVariable(name = "facilityId") UUID facilityId) {
        return listDockDoorsUsecase.listByFacility(facilityId).stream()
                .map(DockDoorResponse::from)
                .toList();
    }

    @PostMapping
    public DockDoorResponse create(
            @PathVariable(name = "facilityId") UUID facilityId, @Valid @RequestBody CreateDockDoorRequest request) {
        return DockDoorResponse.from(createDockDoorUsecase.create(
                new CreateDockDoorCommand(facilityId, userId(), request.code(), request.name())));
    }

    @PutMapping("/{dockDoorId}")
    public DockDoorResponse update(
            @PathVariable(name = "facilityId") UUID facilityId,
            @PathVariable(name = "dockDoorId") UUID dockDoorId,
            @Valid @RequestBody UpdateDockDoorRequest request) {
        return DockDoorResponse.from(updateDockDoorUsecase.update(new UpdateDockDoorCommand(
                facilityId,
                dockDoorId,
                userId(),
                new DockDoorDetails(request.code(), request.name(), request.disabled()),
                request.reason())));
    }

    /** 由新到舊。 */
    @GetMapping("/{dockDoorId}/records")
    public List<DockDoorRecordResponse> listRecords(
            @PathVariable(name = "facilityId") UUID facilityId, @PathVariable(name = "dockDoorId") UUID dockDoorId) {
        return listDockDoorRecordsUsecase.listByDockDoor(facilityId, dockDoorId).stream()
                .map(DockDoorRecordResponse::from)
                .toList();
    }

    private UUID userId() {
        return currentUserAccess.userId().orElse(null);
    }
}
