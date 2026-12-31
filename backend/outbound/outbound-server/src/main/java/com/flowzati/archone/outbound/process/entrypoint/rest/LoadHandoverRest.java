package com.flowzati.archone.outbound.process.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.process.application.invocation.CancelLoadCommand;
import com.flowzati.archone.outbound.process.application.invocation.CloseLoadingCommand;
import com.flowzati.archone.outbound.process.application.invocation.HandOverLoadCommand;
import com.flowzati.archone.outbound.process.application.invocation.LoadCartonCommand;
import com.flowzati.archone.outbound.process.application.usecase.CancelLoadUsecase;
import com.flowzati.archone.outbound.process.application.usecase.CloseLoadingUsecase;
import com.flowzati.archone.outbound.process.application.usecase.GetHandoverManifestUsecase;
import com.flowzati.archone.outbound.process.application.usecase.HandOverLoadUsecase;
import com.flowzati.archone.outbound.process.application.usecase.LoadCartonUsecase;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.CancelLoadRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.HandOverLoadRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.LoadCartonRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.HandoverManifestResponse;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.LoadCartonResponse;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.LoadDepartureResponse;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.OutboundLoadActionResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 交運：掃箱上車、停止加箱、交接清單、確認交接，以及取消沒有用到的班車。 */
@RestController
@RequestMapping("/facilities/{facilityId}/outbound-loads/{loadId}")
public class LoadHandoverRest {

    private final LoadCartonUsecase loadCartonUsecase;
    private final CloseLoadingUsecase closeLoadingUsecase;
    private final GetHandoverManifestUsecase getHandoverManifestUsecase;
    private final HandOverLoadUsecase handOverLoadUsecase;
    private final CancelLoadUsecase cancelLoadUsecase;
    private final CurrentUserAccess currentUserAccess;
    private final BusinessClock clock;

    public LoadHandoverRest(
            LoadCartonUsecase loadCartonUsecase,
            CloseLoadingUsecase closeLoadingUsecase,
            GetHandoverManifestUsecase getHandoverManifestUsecase,
            HandOverLoadUsecase handOverLoadUsecase,
            CancelLoadUsecase cancelLoadUsecase,
            CurrentUserAccess currentUserAccess,
            BusinessClock clock) {
        this.loadCartonUsecase = loadCartonUsecase;
        this.closeLoadingUsecase = closeLoadingUsecase;
        this.getHandoverManifestUsecase = getHandoverManifestUsecase;
        this.handOverLoadUsecase = handOverLoadUsecase;
        this.cancelLoadUsecase = cancelLoadUsecase;
        this.currentUserAccess = currentUserAccess;
        this.clock = clock;
    }

    /** 這張單有問題時不上車，回應列出所有原因。已經在車上的箱子再送一次，結果相同。 */
    @PostMapping("/loaded-cartons")
    public LoadCartonResponse loadCarton(
            @PathVariable(name = "facilityId") UUID facilityId,
            @PathVariable(name = "loadId") UUID loadId,
            @Valid @RequestBody LoadCartonRequest request) {
        return LoadCartonResponse.from(loadCartonUsecase.handle(new LoadCartonCommand(
                facilityId, loadId, request.cartonNo(), currentUserAccess.accessibleOwners(), userId())));
    }

    /** 停止加箱；有問題時不停止，回應列出每張有問題的單。 */
    @PostMapping("/close")
    public LoadDepartureResponse close(
            @PathVariable(name = "facilityId") UUID facilityId, @PathVariable(name = "loadId") UUID loadId) {
        return LoadDepartureResponse.from(closeLoadingUsecase.handle(new CloseLoadingCommand(
                facilityId, loadId, currentUserAccess.accessibleOwners(), userId(), clock.instant())));
    }

    @GetMapping("/handover-manifest")
    public HandoverManifestResponse getManifest(
            @PathVariable(name = "facilityId") UUID facilityId, @PathVariable(name = "loadId") UUID loadId) {
        return HandoverManifestResponse.from(
                getHandoverManifestUsecase.get(facilityId, loadId, currentUserAccess.accessibleOwners()));
    }

    /** 確認交接；有問題時整班車都不交接，回應列出每張有問題的單。已經交接的班車再送一次，結果相同。 */
    @PostMapping("/handover")
    public LoadDepartureResponse handOver(
            @PathVariable(name = "facilityId") UUID facilityId,
            @PathVariable(name = "loadId") UUID loadId,
            @Valid @RequestBody HandOverLoadRequest request) {
        return LoadDepartureResponse.from(handOverLoadUsecase.handle(new HandOverLoadCommand(
                facilityId,
                loadId,
                request.receiverName(),
                currentUserAccess.accessibleOwners(),
                userId(),
                clock.instant())));
    }

    /** 取消沒有用到的班車，要寫原因。 */
    @PostMapping("/cancellation")
    public OutboundLoadActionResponse cancel(
            @PathVariable(name = "facilityId") UUID facilityId,
            @PathVariable(name = "loadId") UUID loadId,
            @Valid @RequestBody CancelLoadRequest request) {
        return new OutboundLoadActionResponse(
                loadId,
                cancelLoadUsecase.handle(
                        new CancelLoadCommand(facilityId, loadId, request.reason(), userId(), clock.instant())));
    }

    private UUID userId() {
        return currentUserAccess.userId().orElse(null);
    }
}
