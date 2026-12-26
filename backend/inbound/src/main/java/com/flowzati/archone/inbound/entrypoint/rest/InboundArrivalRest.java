package com.flowzati.archone.inbound.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inbound.application.invocation.AdjustAcceptedQuantityCommand;
import com.flowzati.archone.inbound.application.invocation.ClosePutawayCommand;
import com.flowzati.archone.inbound.application.invocation.CompleteInspectionCommand;
import com.flowzati.archone.inbound.application.invocation.ConfirmArrivalCommand;
import com.flowzati.archone.inbound.application.invocation.ConfirmPutawayCommand;
import com.flowzati.archone.inbound.application.invocation.ReinspectArrivalCommand;
import com.flowzati.archone.inbound.application.invocation.RetryStockUpdateCommand;
import com.flowzati.archone.inbound.application.invocation.WithdrawArrivalCommand;
import com.flowzati.archone.inbound.application.usecase.AdjustAcceptedQuantityUsecase;
import com.flowzati.archone.inbound.application.usecase.ClosePutawayUsecase;
import com.flowzati.archone.inbound.application.usecase.CompleteInspectionUsecase;
import com.flowzati.archone.inbound.application.usecase.ConfirmArrivalUsecase;
import com.flowzati.archone.inbound.application.usecase.ConfirmPutawayUsecase;
import com.flowzati.archone.inbound.application.usecase.ReinspectArrivalUsecase;
import com.flowzati.archone.inbound.application.usecase.RetryStockUpdateUsecase;
import com.flowzati.archone.inbound.application.usecase.WithdrawArrivalUsecase;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.valueobject.ArrivalLine;
import com.flowzati.archone.inbound.entrypoint.rest.request.AdjustAcceptedQuantityRequest;
import com.flowzati.archone.inbound.entrypoint.rest.request.CompleteInspectionRequest;
import com.flowzati.archone.inbound.entrypoint.rest.request.ConfirmArrivalRequest;
import com.flowzati.archone.inbound.entrypoint.rest.request.ConfirmPutawayRequest;
import com.flowzati.archone.inbound.entrypoint.rest.request.ReasonRequest;
import com.flowzati.archone.inbound.entrypoint.rest.request.ReinspectArrivalRequest;
import com.flowzati.archone.inbound.entrypoint.rest.response.InboundOrderResponse;
import jakarta.validation.Valid;
import java.util.List;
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
    private final ReinspectArrivalUsecase reinspectArrivalUsecase;
    private final AdjustAcceptedQuantityUsecase adjustAcceptedQuantityUsecase;
    private final ConfirmPutawayUsecase confirmPutawayUsecase;
    private final ClosePutawayUsecase closePutawayUsecase;
    private final RetryStockUpdateUsecase retryStockUpdateUsecase;
    private final CurrentUserAccess currentUserAccess;
    private final BusinessClock clock;

    public InboundArrivalRest(
            ConfirmArrivalUsecase confirmArrivalUsecase,
            WithdrawArrivalUsecase withdrawArrivalUsecase,
            CompleteInspectionUsecase completeInspectionUsecase,
            ReinspectArrivalUsecase reinspectArrivalUsecase,
            AdjustAcceptedQuantityUsecase adjustAcceptedQuantityUsecase,
            ConfirmPutawayUsecase confirmPutawayUsecase,
            ClosePutawayUsecase closePutawayUsecase,
            RetryStockUpdateUsecase retryStockUpdateUsecase,
            CurrentUserAccess currentUserAccess,
            BusinessClock clock) {
        this.confirmArrivalUsecase = confirmArrivalUsecase;
        this.withdrawArrivalUsecase = withdrawArrivalUsecase;
        this.completeInspectionUsecase = completeInspectionUsecase;
        this.reinspectArrivalUsecase = reinspectArrivalUsecase;
        this.adjustAcceptedQuantityUsecase = adjustAcceptedQuantityUsecase;
        this.confirmPutawayUsecase = confirmPutawayUsecase;
        this.closePutawayUsecase = closePutawayUsecase;
        this.retryStockUpdateUsecase = retryStockUpdateUsecase;
        this.currentUserAccess = currentUserAccess;
        this.clock = clock;
    }

    @PostMapping
    public InboundOrderResponse confirmArrival(
            @PathVariable(name = "inboundOrderId") UUID inboundOrderId,
            @Valid @RequestBody ConfirmArrivalRequest request) {
        return respond(confirmArrivalUsecase.confirm(new ConfirmArrivalCommand(
                inboundOrderId,
                request.arrivalId(),
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null))));
    }

    @PostMapping("/{arrivalId}/withdrawal")
    public InboundOrderResponse withdrawArrival(
            @PathVariable(name = "inboundOrderId") UUID inboundOrderId,
            @PathVariable(name = "arrivalId") UUID arrivalId) {
        return respond(withdrawArrivalUsecase.withdraw(new WithdrawArrivalCommand(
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
        return respond(completeInspectionUsecase.complete(new CompleteInspectionCommand(
                inboundOrderId,
                arrivalId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                arrivalLines(request.lines()),
                request.moreExpected())));
    }

    /** 還沒有貨上架前更正整車的驗收結果。 */
    @PostMapping("/{arrivalId}/reinspection")
    public InboundOrderResponse reinspect(
            @PathVariable(name = "inboundOrderId") UUID inboundOrderId,
            @PathVariable(name = "arrivalId") UUID arrivalId,
            @Valid @RequestBody ReinspectArrivalRequest request) {
        return respond(reinspectArrivalUsecase.reinspect(new ReinspectArrivalCommand(
                inboundOrderId,
                arrivalId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                arrivalLines(request.lines()),
                request.moreExpected(),
                request.reason())));
    }

    private static List<ArrivalLine> arrivalLines(List<CompleteInspectionRequest.Line> lines) {
        return lines.stream()
                .map(line -> new ArrivalLine(line.skuCode(), line.acceptedQuantity(), line.damagedQuantity()))
                .toList();
    }

    @PostMapping("/{arrivalId}/quantity-adjustments")
    public InboundOrderResponse adjustAcceptedQuantity(
            @PathVariable(name = "inboundOrderId") UUID inboundOrderId,
            @PathVariable(name = "arrivalId") UUID arrivalId,
            @Valid @RequestBody AdjustAcceptedQuantityRequest request) {
        return respond(adjustAcceptedQuantityUsecase.adjust(new AdjustAcceptedQuantityCommand(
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
        return respond(confirmPutawayUsecase.confirm(new ConfirmPutawayCommand(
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
        return respond(closePutawayUsecase.close(new ClosePutawayCommand(
                inboundOrderId,
                arrivalId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                request.reason())));
    }

    /** 需要處理的上架紀錄排除問題後，再試一次增加庫存。 */
    @PostMapping("/{arrivalId}/putaways/{putawayId}/stock-update-retry")
    public InboundOrderResponse retryStockUpdate(
            @PathVariable(name = "inboundOrderId") UUID inboundOrderId,
            @PathVariable(name = "arrivalId") UUID arrivalId,
            @PathVariable(name = "putawayId") UUID putawayId) {
        return respond(retryStockUpdateUsecase.retry(new RetryStockUpdateCommand(
                inboundOrderId,
                arrivalId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                putawayId)));
    }

    private InboundOrderResponse respond(InboundOrder order) {
        return InboundOrderResponse.from(order, clock.today());
    }
}
