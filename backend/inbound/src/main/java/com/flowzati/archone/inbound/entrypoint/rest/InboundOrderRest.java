package com.flowzati.archone.inbound.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inbound.application.invocation.CancelInboundOrderCommand;
import com.flowzati.archone.inbound.application.invocation.CloseReceivingCommand;
import com.flowzati.archone.inbound.application.invocation.CreateInboundOrderCommand;
import com.flowzati.archone.inbound.application.invocation.GetInboundOrderQuery;
import com.flowzati.archone.inbound.application.invocation.ListRecentInboundOrdersQuery;
import com.flowzati.archone.inbound.application.invocation.UpdateInboundOrderNoteCommand;
import com.flowzati.archone.inbound.application.usecase.CancelInboundOrderUsecase;
import com.flowzati.archone.inbound.application.usecase.CloseReceivingUsecase;
import com.flowzati.archone.inbound.application.usecase.CreateInboundOrderUsecase;
import com.flowzati.archone.inbound.application.usecase.GetInboundOrderUsecase;
import com.flowzati.archone.inbound.application.usecase.ListRecentInboundOrdersUsecase;
import com.flowzati.archone.inbound.application.usecase.UpdateInboundOrderNoteUsecase;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.valueobject.InboundOrderLine;
import com.flowzati.archone.inbound.entrypoint.rest.request.CreateInboundOrderRequest;
import com.flowzati.archone.inbound.entrypoint.rest.request.ReasonRequest;
import com.flowzati.archone.inbound.entrypoint.rest.request.UpdateNoteRequest;
import com.flowzati.archone.inbound.entrypoint.rest.response.InboundOrderResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 入庫單本身的操作；每一車的操作在 {@link InboundArrivalRest}。 */
@RestController
@RequestMapping("/inbound-orders")
public class InboundOrderRest {
    private static final int DEFAULT_LIMIT = 20;
    private static final int MIN_LIMIT = 1;
    private static final int MAX_LIMIT = 100;

    private final CreateInboundOrderUsecase createInboundOrderUsecase;
    private final CancelInboundOrderUsecase cancelInboundOrderUsecase;
    private final CloseReceivingUsecase closeReceivingUsecase;
    private final UpdateInboundOrderNoteUsecase updateInboundOrderNoteUsecase;
    private final GetInboundOrderUsecase getInboundOrderUsecase;
    private final ListRecentInboundOrdersUsecase listRecentInboundOrdersUsecase;
    private final CurrentUserAccess currentUserAccess;
    private final BusinessClock clock;

    public InboundOrderRest(
            CreateInboundOrderUsecase createInboundOrderUsecase,
            CancelInboundOrderUsecase cancelInboundOrderUsecase,
            CloseReceivingUsecase closeReceivingUsecase,
            UpdateInboundOrderNoteUsecase updateInboundOrderNoteUsecase,
            GetInboundOrderUsecase getInboundOrderUsecase,
            ListRecentInboundOrdersUsecase listRecentInboundOrdersUsecase,
            CurrentUserAccess currentUserAccess,
            BusinessClock clock) {
        this.createInboundOrderUsecase = createInboundOrderUsecase;
        this.cancelInboundOrderUsecase = cancelInboundOrderUsecase;
        this.closeReceivingUsecase = closeReceivingUsecase;
        this.updateInboundOrderNoteUsecase = updateInboundOrderNoteUsecase;
        this.getInboundOrderUsecase = getInboundOrderUsecase;
        this.listRecentInboundOrdersUsecase = listRecentInboundOrdersUsecase;
        this.currentUserAccess = currentUserAccess;
        this.clock = clock;
    }

    @PostMapping
    public InboundOrderResponse create(@Valid @RequestBody CreateInboundOrderRequest request) {
        currentUserAccess.accessibleOwners().requireAccess(request.ownerId());
        return respond(createInboundOrderUsecase.create(new CreateInboundOrderCommand(
                request.inboundOrderId(),
                request.ownerId(),
                request.facilityId(),
                request.externalOrderNo().strip(),
                request.expectedArrivalDate(),
                request.lines().stream()
                        .map(line -> new InboundOrderLine(line.skuCode(), line.expectedQuantity()))
                        .toList(),
                request.note(),
                Boolean.TRUE.equals(request.duplicateOrderNoConfirmed()),
                currentUserAccess.userId().orElse(null))));
    }

    @GetMapping
    public List<InboundOrderResponse> listRecent(
            @RequestParam(name = "limit", defaultValue = "" + DEFAULT_LIMIT) int limit,
            @RequestParam(name = "ownerId", required = false) UUID ownerId,
            @RequestParam(name = "externalOrderNo", required = false) String externalOrderNo) {
        if (limit < MIN_LIMIT || limit > MAX_LIMIT) {
            throw new IllegalArgumentException(
                    "limit must be between " + MIN_LIMIT + " and " + MAX_LIMIT + ", but was " + limit);
        }
        ListRecentInboundOrdersQuery query = new ListRecentInboundOrdersQuery(
                currentUserAccess.accessibleOwners().narrowTo(ownerId),
                externalOrderNo == null ? null : externalOrderNo.strip(),
                limit);
        return listRecentInboundOrdersUsecase.list(query).stream()
                .map(this::respond)
                .toList();
    }

    @GetMapping("/{inboundOrderId}")
    public InboundOrderResponse get(@PathVariable(name = "inboundOrderId") UUID inboundOrderId) {
        return respond(getInboundOrderUsecase.get(
                new GetInboundOrderQuery(inboundOrderId, currentUserAccess.accessibleOwners())));
    }

    @PutMapping("/{inboundOrderId}/note")
    public InboundOrderResponse updateNote(
            @PathVariable(name = "inboundOrderId") UUID inboundOrderId, @Valid @RequestBody UpdateNoteRequest request) {
        return respond(updateInboundOrderNoteUsecase.update(new UpdateInboundOrderNoteCommand(
                inboundOrderId, currentUserAccess.accessibleOwners(), request.note())));
    }

    @PostMapping("/{inboundOrderId}/cancellation")
    public InboundOrderResponse cancel(
            @PathVariable(name = "inboundOrderId") UUID inboundOrderId, @Valid @RequestBody ReasonRequest request) {
        return respond(cancelInboundOrderUsecase.cancel(new CancelInboundOrderCommand(
                inboundOrderId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                request.reason())));
    }

    @PostMapping("/{inboundOrderId}/receiving-closure")
    public InboundOrderResponse closeReceiving(
            @PathVariable(name = "inboundOrderId") UUID inboundOrderId, @Valid @RequestBody ReasonRequest request) {
        return respond(closeReceivingUsecase.close(new CloseReceivingCommand(
                inboundOrderId,
                currentUserAccess.accessibleOwners(),
                currentUserAccess.userId().orElse(null),
                request.reason())));
    }

    private InboundOrderResponse respond(InboundOrder order) {
        return InboundOrderResponse.from(order, clock.today());
    }
}
