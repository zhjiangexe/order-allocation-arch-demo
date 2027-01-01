package com.flowzati.archone.outbound.process.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.outbound.process.application.invocation.AcceptShortDatedGoodsCommand;
import com.flowzati.archone.outbound.process.application.usecase.AcceptShortDatedGoodsUsecase;
import com.flowzati.archone.outbound.process.application.usecase.ListShortDatedShipmentsUsecase;
import com.flowzati.archone.outbound.process.entrypoint.rest.request.AcceptShortDatedGoodsRequest;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.ShipmentActionResponse;
import com.flowzati.archone.outbound.process.entrypoint.rest.response.ShortDatedShipmentResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 貨揀好以後變得不夠新鮮的出貨單：列出來，由貨主決定要不要照出。 */
@RestController
public class ShortDatedShipmentRest {

    private final ListShortDatedShipmentsUsecase listShortDatedShipmentsUsecase;
    private final AcceptShortDatedGoodsUsecase acceptShortDatedGoodsUsecase;
    private final CurrentUserAccess currentUserAccess;
    private final BusinessClock clock;

    public ShortDatedShipmentRest(
            ListShortDatedShipmentsUsecase listShortDatedShipmentsUsecase,
            AcceptShortDatedGoodsUsecase acceptShortDatedGoodsUsecase,
            CurrentUserAccess currentUserAccess,
            BusinessClock clock) {
        this.listShortDatedShipmentsUsecase = listShortDatedShipmentsUsecase;
        this.acceptShortDatedGoodsUsecase = acceptShortDatedGoodsUsecase;
        this.currentUserAccess = currentUserAccess;
        this.clock = clock;
    }

    @GetMapping("/short-dated-shipments")
    public List<ShortDatedShipmentResponse> list(@RequestParam(name = "ownerId") UUID ownerId) {
        currentUserAccess.accessibleOwners().requireAccess(ownerId);
        return listShortDatedShipmentsUsecase.list(ownerId).stream()
                .map(ShortDatedShipmentResponse::from)
                .toList();
    }

    @PostMapping("/shipments/{shipmentId}/short-dated-acceptances")
    public ShipmentActionResponse accept(
            @PathVariable(name = "shipmentId") UUID shipmentId,
            @Valid @RequestBody AcceptShortDatedGoodsRequest request) {
        return new ShipmentActionResponse(
                shipmentId,
                acceptShortDatedGoodsUsecase.execute(new AcceptShortDatedGoodsCommand(
                        shipmentId,
                        request.toBatches(),
                        currentUserAccess.accessibleOwners(),
                        currentUserAccess.userId().orElse(null),
                        request.reason(),
                        clock.instant())));
    }
}
