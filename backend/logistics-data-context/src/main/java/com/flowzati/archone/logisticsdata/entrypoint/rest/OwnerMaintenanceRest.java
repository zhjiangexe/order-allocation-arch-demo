package com.flowzati.archone.logisticsdata.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.logisticsdata.application.invocation.CreateOwnerCommand;
import com.flowzati.archone.logisticsdata.application.invocation.UpdateOwnerCommand;
import com.flowzati.archone.logisticsdata.application.usecase.CreateOwnerUsecase;
import com.flowzati.archone.logisticsdata.application.usecase.ListOwnerRecordsUsecase;
import com.flowzati.archone.logisticsdata.application.usecase.UpdateOwnerUsecase;
import com.flowzati.archone.logisticsdata.domain.valueobject.OwnerDetails;
import com.flowzati.archone.logisticsdata.entrypoint.rest.request.CreateOwnerRequest;
import com.flowzati.archone.logisticsdata.entrypoint.rest.request.UpdateOwnerRequest;
import com.flowzati.archone.logisticsdata.entrypoint.rest.response.OwnerRecordResponse;
import com.flowzati.archone.logisticsdata.entrypoint.rest.response.OwnerResponse;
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

/** 倉庫人員新增與修改貨主，以及貨主能使用哪些倉庫；每次都留下紀錄。 */
@RestController
@RequestMapping("/owners")
public class OwnerMaintenanceRest {

    private final CreateOwnerUsecase createOwnerUsecase;
    private final UpdateOwnerUsecase updateOwnerUsecase;
    private final ListOwnerRecordsUsecase listOwnerRecordsUsecase;
    private final CurrentUserAccess currentUserAccess;

    public OwnerMaintenanceRest(
            CreateOwnerUsecase createOwnerUsecase,
            UpdateOwnerUsecase updateOwnerUsecase,
            ListOwnerRecordsUsecase listOwnerRecordsUsecase,
            CurrentUserAccess currentUserAccess) {
        this.createOwnerUsecase = createOwnerUsecase;
        this.updateOwnerUsecase = updateOwnerUsecase;
        this.listOwnerRecordsUsecase = listOwnerRecordsUsecase;
        this.currentUserAccess = currentUserAccess;
    }

    @PostMapping
    public OwnerResponse create(@Valid @RequestBody CreateOwnerRequest request) {
        return OwnerResponse.from(createOwnerUsecase.create(new CreateOwnerCommand(
                userId(), new OwnerDetails(request.code(), request.name(), request.facilityIds()))));
    }

    @PutMapping("/{ownerId}")
    public OwnerResponse update(
            @PathVariable(name = "ownerId") UUID ownerId, @Valid @RequestBody UpdateOwnerRequest request) {
        currentUserAccess.accessibleOwners().requireAccess(ownerId);
        return OwnerResponse.from(updateOwnerUsecase.update(new UpdateOwnerCommand(
                ownerId,
                userId(),
                new OwnerDetails(request.code(), request.name(), request.facilityIds()),
                request.reason())));
    }

    /** 由新到舊。 */
    @GetMapping("/{ownerId}/records")
    public List<OwnerRecordResponse> listRecords(@PathVariable(name = "ownerId") UUID ownerId) {
        currentUserAccess.accessibleOwners().requireAccess(ownerId);
        return listOwnerRecordsUsecase.listByOwner(ownerId).stream()
                .map(OwnerRecordResponse::from)
                .toList();
    }

    private UUID userId() {
        return currentUserAccess.userId().orElse(null);
    }
}
