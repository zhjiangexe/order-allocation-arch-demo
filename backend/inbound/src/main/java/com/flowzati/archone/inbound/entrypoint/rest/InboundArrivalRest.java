package com.flowzati.archone.inbound.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.inbound.application.invocation.AdjustAcceptedQuantityCommand;
import com.flowzati.archone.inbound.application.invocation.ClosePutawayCommand;
import com.flowzati.archone.inbound.application.invocation.CompleteInspectionCommand;
import com.flowzati.archone.inbound.application.invocation.ConfirmArrivalCommand;
import com.flowzati.archone.inbound.application.invocation.ConfirmPutawayCommand;
import com.flowzati.archone.inbound.application.invocation.WithdrawArrivalCommand;
import com.flowzati.archone.inbound.application.usecase.AdjustAcceptedQuantityUsecase;
import com.flowzati.archone.inbound.application.usecase.ClosePutawayUsecase;
import com.flowzati.archone.inbound.application.usecase.CompleteInspectionUsecase;
import com.flowzati.archone.inbound.application.usecase.ConfirmArrivalUsecase;
import com.flowzati.archone.inbound.application.usecase.ConfirmPutawayUsecase;
import com.flowzati.archone.inbound.application.usecase.WithdrawArrivalUsecase;
import com.flowzati.archone.inbound.domain.valueobject.ArrivalLine;
import com.flowzati.archone.inbound.entrypoint.rest.request.AdjustAcceptedQuantityRequest;
import com.flowzati.archone.inbound.entrypoint.rest.request.CompleteInspectionRequest;
import com.flowzati.archone.inbound.entrypoint.rest.request.ConfirmArrivalRequest;
import com.flowzati.archone.inbound.entrypoint.rest.request.ConfirmPutawayRequest;
import com.flowzati.archone.inbound.entrypoint.rest.request.ReasonRequest;
import com.flowzati.archone.inbound.entrypoint.rest.response.InboundOrderResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 入庫單裡每一車的操作：到倉、驗收與上架。 */
@RestController
@RequestMapping("/inbound-orders/{inboundOrderId}/arrivals")
public class InboundArrivalRest {

    private final ConfirmArrivalUsecase confirmArrivalUsecase;
    private final WithdrawArrivalUsecase withdrawArrivalUsecase;
    private final CompleteInspectionUsecase completeInspectionUsecase;
    private final AdjustAcceptedQuantityUsecase adjustAcceptedQuantityUsecase;
    private final ConfirmPutawayUsecase confirmPutawayUsecase;
    private final ClosePutawayUsecase closePutawayUsecase;
    private final CurrentUserAccess currentUserAccess;

    public InboundArrivalRest(
            ConfirmArrivalUsecase confirmArrivalUsecase,
            WithdrawArrivalUsecase withdrawArrivalUsecase,
            CompleteInspectionUsecase completeInspectionUsecase,
            AdjustAcceptedQuantityUsecase adjustAcceptedQuantityUsecase,
            ConfirmPutawayUsecase confirmPutawayUsecase,
            ClosePutawayUsecase closePutawayUsecase,
            CurrentUserAccess currentUserAccess) {
        this.confirmArrivalUsecase = confirmArrivalUsecase;
        this.withdrawArrivalUsecase = withdrawArrivalUsecase;
        this.completeInspectionUsecase = completeInspectionUsecase;
        this.adjustAcceptedQuantityUsecase = adjustAcceptedQuantityUsecase;
        this.confirmPutawayUsecase = confirmPutawayUsecase;
        this.closePutawayUsecase = closePutawayUsecase;
        this.currentUserAccess = currentUserAccess;
    }

    @PostMapping
    public InboundOrderResponse confirmArrival(
            @PathVariable(name = "inboundOrderId") UUID inboundOrderId,
            @Valid @RequestBody ConfirmArrivalRequest request) {
        return InboundOrderResponse.from(confirmArrivalUsecase.confirm(new ConfirmArrivalCommand(
                inboundOrderId,
                request.arrivalId(),
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null))));
    }

    @PostMapping("/{arrivalId}/withdrawal")
    public InboundOrderResponse withdrawArrival(
            @PathVariable(name = "inboundOrderId") UUID inboundOrderId,
            @PathVariable(name = "arrivalId") UUID arrivalId) {
        return InboundOrderResponse.from(withdrawArrivalUsecase.withdraw(new WithdrawArrivalCommand(
                inboundOrderId,
                arrivalId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null))));
    }

    @PostMapping("/{arrivalId}/inspection")
    public InboundOrderResponse completeInspection(
            @PathVariable(name = "inboundOrderId") UUID inboundOrderId,
            @PathVariable(name = "arrivalId") UUID arrivalId,
            @Valid @RequestBody CompleteInspectionRequest request) {
        return InboundOrderResponse.from(completeInspectionUsecase.complete(new CompleteInspectionCommand(
                inboundOrderId,
                arrivalId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                request.lines().stream()
                        .map(line -> new ArrivalLine(line.skuCode(), line.acceptedQuantity(), line.damagedQuantity()))
                        .toList(),
                request.moreExpected())));
    }

    @PostMapping("/{arrivalId}/quantity-adjustments")
    public InboundOrderResponse adjustAcceptedQuantity(
            @PathVariable(name = "inboundOrderId") UUID inboundOrderId,
            @PathVariable(name = "arrivalId") UUID arrivalId,
            @Valid @RequestBody AdjustAcceptedQuantityRequest request) {
        return InboundOrderResponse.from(adjustAcceptedQuantityUsecase.adjust(new AdjustAcceptedQuantityCommand(
                inboundOrderId,
                arrivalId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                request.skuCode(),
                request.acceptedQuantity(),
                request.moreExpected(),
                request.reason())));
    }

    @PostMapping("/{arrivalId}/putaways")
    public InboundOrderResponse confirmPutaway(
            @PathVariable(name = "inboundOrderId") UUID inboundOrderId,
            @PathVariable(name = "arrivalId") UUID arrivalId,
            @Valid @RequestBody ConfirmPutawayRequest request) {
        return InboundOrderResponse.from(confirmPutawayUsecase.confirm(new ConfirmPutawayCommand(
                inboundOrderId,
                arrivalId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                request.putawayId(),
                request.skuCode(),
                request.locationId(),
                request.inDate(),
                request.expiryDate(),
                request.quantity(),
                request.overageReason())));
    }

    @PostMapping("/{arrivalId}/putaway-closure")
    public InboundOrderResponse closePutaway(
            @PathVariable(name = "inboundOrderId") UUID inboundOrderId,
            @PathVariable(name = "arrivalId") UUID arrivalId,
            @Valid @RequestBody ReasonRequest request) {
        return InboundOrderResponse.from(closePutawayUsecase.close(new ClosePutawayCommand(
                inboundOrderId,
                arrivalId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                request.reason())));
    }
}
