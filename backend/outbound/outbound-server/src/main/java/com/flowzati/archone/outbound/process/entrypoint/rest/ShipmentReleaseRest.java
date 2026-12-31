package com.flowzati.archone.outbound.process.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.process.application.invocation.UnreleaseShipmentCommand;
import com.flowzati.archone.outbound.process.application.usecase.UnreleaseShipmentUsecase;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.ReleaseWaveRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.ShipmentReasonRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.ReleaseQueueEntryResponse;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.ReleaseWaveResponse;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.ShipmentActionResponse;
import com.flowzati.archone.outbound.shipment.application.invocation.ExpediteShipmentCommand;
import com.flowzati.archone.outbound.shipment.application.invocation.ListReleaseQueueQuery;
import com.flowzati.archone.outbound.shipment.application.usecase.ExpediteShipmentUsecase;
import com.flowzati.archone.outbound.shipment.application.usecase.ListReleaseQueueUsecase;
import com.flowzati.archone.outbound.wave.application.invocation.ReleaseWaveCommand;
import com.flowzati.archone.outbound.wave.application.usecase.ReleaseWaveUsecase;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 派工：列出待放行與已放行的出貨單，放行、收回、調到最前面。人員畫面與之後的定時派工共用這些 Usecase。 */
@RestController
public class ShipmentReleaseRest {

    private final ListReleaseQueueUsecase listReleaseQueueUsecase;
    private final ReleaseWaveUsecase releaseWaveUsecase;
    private final UnreleaseShipmentUsecase unreleaseShipmentUsecase;
    private final ExpediteShipmentUsecase expediteShipmentUsecase;
    private final CurrentUserAccess currentUserAccess;
    private final BusinessClock clock;

    public ShipmentReleaseRest(
            ListReleaseQueueUsecase listReleaseQueueUsecase,
            ReleaseWaveUsecase releaseWaveUsecase,
            UnreleaseShipmentUsecase unreleaseShipmentUsecase,
            ExpediteShipmentUsecase expediteShipmentUsecase,
            CurrentUserAccess currentUserAccess,
            BusinessClock clock) {
        this.listReleaseQueueUsecase = listReleaseQueueUsecase;
        this.releaseWaveUsecase = releaseWaveUsecase;
        this.unreleaseShipmentUsecase = unreleaseShipmentUsecase;
        this.expediteShipmentUsecase = expediteShipmentUsecase;
        this.currentUserAccess = currentUserAccess;
        this.clock = clock;
    }

    /** 沒有權限的設施與不存在的設施一樣回傳空清單，不透露它是否存在。 */
    @GetMapping("/shipments")
    public List<ReleaseQueueEntryResponse> listReleaseQueue(
            @RequestParam(name = "facilityId") UUID facilityId,
            @RequestParam(name = "ownerId", required = false) UUID ownerId) {
        if (!currentUserAccess.canAccessFacility(facilityId)) {
            return List.of();
        }
        return listReleaseQueueUsecase
                .list(new ListReleaseQueueQuery(
                        facilityId, currentUserAccess.accessibleOwners().narrowTo(ownerId)))
                .stream()
                .map(ReleaseQueueEntryResponse::from)
                .toList();
    }

    /** 放行一批出貨單；這一次放行就是一個波次。 */
    @PostMapping("/waves")
    public ReleaseWaveResponse releaseWave(@Valid @RequestBody ReleaseWaveRequest request) {
        if (request.ownerId() != null) {
            currentUserAccess.accessibleOwners().requireAccess(request.ownerId());
        }
        return ReleaseWaveResponse.from(releaseWaveUsecase.handle(new ReleaseWaveCommand(
                request.waveId(),
                request.facilityId(),
                request.ownerId(),
                request.dispatchByCutoff(),
                request.shipmentIds(),
                clock.instant(),
                currentUserAccess.userId().orElse(null))));
    }

    @PostMapping("/shipments/{shipmentId}/unrelease")
    public ShipmentActionResponse unrelease(
            @PathVariable(name = "shipmentId") UUID shipmentId, @Valid @RequestBody ShipmentReasonRequest request) {
        return new ShipmentActionResponse(
                shipmentId,
                unreleaseShipmentUsecase.execute(new UnreleaseShipmentCommand(
                        shipmentId,
                        currentUserAccess.accessibleOwners(),
                        currentUserAccess.userId().orElse(null),
                        request.reason(),
                        clock.instant())));
    }

    @PostMapping("/shipments/{shipmentId}/expedite")
    public ShipmentActionResponse expedite(
            @PathVariable(name = "shipmentId") UUID shipmentId, @Valid @RequestBody ShipmentReasonRequest request) {
        return new ShipmentActionResponse(
                shipmentId,
                expediteShipmentUsecase.execute(new ExpediteShipmentCommand(
                        shipmentId,
                        currentUserAccess.accessibleOwners(),
                        currentUserAccess.userId().orElse(null),
                        request.reason(),
                        clock.instant())));
    }
}
