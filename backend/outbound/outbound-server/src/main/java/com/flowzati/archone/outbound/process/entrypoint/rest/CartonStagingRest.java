package com.flowzati.archone.outbound.process.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.process.application.invocation.GetCartonStagingQuery;
import com.flowzati.archone.outbound.process.application.invocation.StageCartonCommand;
import com.flowzati.archone.outbound.process.application.usecase.GetCartonStagingUsecase;
import com.flowzati.archone.outbound.process.application.usecase.StageCartonUsecase;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.StageCartonRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.CartonStagingResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 集貨掃描：掃箱號看要放到哪個門口，再掃門口確認。 */
@RestController
@RequestMapping("/facilities/{facilityId}/cartons/{cartonNo}/staging")
public class CartonStagingRest {

    private final GetCartonStagingUsecase getCartonStagingUsecase;
    private final StageCartonUsecase stageCartonUsecase;
    private final CurrentUserAccess currentUserAccess;
    private final BusinessClock clock;

    public CartonStagingRest(
            GetCartonStagingUsecase getCartonStagingUsecase,
            StageCartonUsecase stageCartonUsecase,
            CurrentUserAccess currentUserAccess,
            BusinessClock clock) {
        this.getCartonStagingUsecase = getCartonStagingUsecase;
        this.stageCartonUsecase = stageCartonUsecase;
        this.currentUserAccess = currentUserAccess;
        this.clock = clock;
    }

    @GetMapping
    public CartonStagingResponse get(
            @PathVariable(name = "facilityId") UUID facilityId, @PathVariable(name = "cartonNo") String cartonNo) {
        return CartonStagingResponse.from(getCartonStagingUsecase.get(
                new GetCartonStagingQuery(facilityId, cartonNo, currentUserAccess.accessibleOwners())));
    }

    /** 已經在這個門口的箱子再送一次，結果相同。 */
    @PostMapping
    public CartonStagingResponse stage(
            @PathVariable(name = "facilityId") UUID facilityId,
            @PathVariable(name = "cartonNo") String cartonNo,
            @Valid @RequestBody StageCartonRequest request) {
        return CartonStagingResponse.from(stageCartonUsecase.handle(new StageCartonCommand(
                facilityId,
                cartonNo,
                request.scannedDockDoorId(),
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                clock.instant())));
    }
}
