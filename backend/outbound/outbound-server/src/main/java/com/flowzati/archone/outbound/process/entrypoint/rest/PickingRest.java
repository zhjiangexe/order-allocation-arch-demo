package com.flowzati.archone.outbound.process.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.process.application.invocation.ConfirmScannedPickCommand;
import com.flowzati.archone.outbound.process.application.invocation.GetCurrentPickingWorkQuery;
import com.flowzati.archone.outbound.process.application.invocation.PausePickingWorkCommand;
import com.flowzati.archone.outbound.process.application.invocation.StartNextPickingWorkCommand;
import com.flowzati.archone.outbound.process.application.invocation.TakeOverPickingWorkCommand;
import com.flowzati.archone.outbound.process.application.usecase.ConfirmScannedPickUsecase;
import com.flowzati.archone.outbound.process.application.usecase.GetCurrentPickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.PausePickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.StartNextPickingWorkUsecase;
import com.flowzati.archone.outbound.process.application.usecase.TakeOverPickingWorkUsecase;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.ConfirmPickRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.PausePickingRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.ShipmentReasonRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.StartPickingRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.CurrentPickingWorkResponse;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.PickingWorkActionResponse;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.PickingWorkResponse;
import jakarta.validation.Valid;
import java.util.Optional;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 人員揀貨：領取下一張工作、逐筆確認、缺貨時先停下、接手別人還沒揀完的工作。 */
@RestController
public class PickingRest {

    private final StartNextPickingWorkUsecase startNextPickingWorkUsecase;
    private final GetCurrentPickingWorkUsecase getCurrentPickingWorkUsecase;
    private final ConfirmScannedPickUsecase confirmScannedPickUsecase;
    private final TakeOverPickingWorkUsecase takeOverPickingWorkUsecase;
    private final PausePickingWorkUsecase pausePickingWorkUsecase;
    private final CurrentUserAccess currentUserAccess;
    private final BusinessClock clock;

    public PickingRest(
            StartNextPickingWorkUsecase startNextPickingWorkUsecase,
            GetCurrentPickingWorkUsecase getCurrentPickingWorkUsecase,
            ConfirmScannedPickUsecase confirmScannedPickUsecase,
            TakeOverPickingWorkUsecase takeOverPickingWorkUsecase,
            PausePickingWorkUsecase pausePickingWorkUsecase,
            CurrentUserAccess currentUserAccess,
            BusinessClock clock) {
        this.startNextPickingWorkUsecase = startNextPickingWorkUsecase;
        this.getCurrentPickingWorkUsecase = getCurrentPickingWorkUsecase;
        this.confirmScannedPickUsecase = confirmScannedPickUsecase;
        this.takeOverPickingWorkUsecase = takeOverPickingWorkUsecase;
        this.pausePickingWorkUsecase = pausePickingWorkUsecase;
        this.currentUserAccess = currentUserAccess;
        this.clock = clock;
    }

    /** 手上有還沒揀完的工作就回傳它，沒有就領佇列的下一張；沒有權限的設施與沒有單可揀一樣回傳空的。 */
    @PostMapping("/picking-works/start")
    public CurrentPickingWorkResponse start(@Valid @RequestBody StartPickingRequest request) {
        if (!currentUserAccess.canAccessFacility(request.facilityId())) {
            return CurrentPickingWorkResponse.from(Optional.empty());
        }
        return CurrentPickingWorkResponse.from(startNextPickingWorkUsecase.handle(new StartNextPickingWorkCommand(
                request.facilityId(),
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                clock.instant())));
    }

    /** 重新整理畫面時找回手上還沒揀完的工作；不會領新的。 */
    @GetMapping("/picking-works/current")
    public CurrentPickingWorkResponse current(@RequestParam(name = "facilityId") UUID facilityId) {
        if (!currentUserAccess.canAccessFacility(facilityId)) {
            return CurrentPickingWorkResponse.from(Optional.empty());
        }
        return CurrentPickingWorkResponse.from(getCurrentPickingWorkUsecase.find(new GetCurrentPickingWorkQuery(
                facilityId, currentUserAccess.userId().orElse(null))));
    }

    @PostMapping("/pick-tasks/{pickTaskId}/confirm")
    public PickingWorkResponse confirm(
            @PathVariable(name = "pickTaskId") UUID pickTaskId, @Valid @RequestBody ConfirmPickRequest request) {
        return PickingWorkResponse.from(confirmScannedPickUsecase.handle(new ConfirmScannedPickCommand(
                pickTaskId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                request.scannedLocationId(),
                request.scannedSkuCode(),
                request.quantity(),
                Boolean.TRUE.equals(request.expiryConfirmed()),
                request.confirmedExpiryDate(),
                request.unscannableReason(),
                request.shortageReason(),
                clock.instant())));
    }

    /** 只剩缺的貨時停下來等補貨，之後可以領下一張。 */
    @PostMapping("/picking-works/{pickingWorkId}/pause")
    public PickingWorkActionResponse pause(
            @PathVariable(name = "pickingWorkId") UUID pickingWorkId, @Valid @RequestBody PausePickingRequest request) {
        return new PickingWorkActionResponse(
                pickingWorkId,
                pausePickingWorkUsecase.execute(new PausePickingWorkCommand(
                        pickingWorkId,
                        currentUserAccess.accessibleOwners(),
                        currentUserAccess.userId().orElse(null),
                        request.holdingPlace())));
    }

    @PostMapping("/picking-works/{pickingWorkId}/takeover")
    public PickingWorkActionResponse takeOver(
            @PathVariable(name = "pickingWorkId") UUID pickingWorkId,
            @Valid @RequestBody ShipmentReasonRequest request) {
        return new PickingWorkActionResponse(
                pickingWorkId,
                takeOverPickingWorkUsecase.execute(new TakeOverPickingWorkCommand(
                        pickingWorkId,
                        currentUserAccess.accessibleOwners(),
                        currentUserAccess.userId().orElse(null),
                        request.reason())));
    }
}
