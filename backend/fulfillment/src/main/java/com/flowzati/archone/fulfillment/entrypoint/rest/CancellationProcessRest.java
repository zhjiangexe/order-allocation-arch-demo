package com.flowzati.archone.fulfillment.entrypoint.rest;

import com.flowzati.archone.foundation.access.CurrentUserAccess;
import com.flowzati.archone.fulfillment.application.invocation.VerifyOrderAccessCommand;
import com.flowzati.archone.fulfillment.application.usecase.GetCancellationProcessUsecase;
import com.flowzati.archone.fulfillment.application.usecase.VerifyOrderAccessUsecase;
import com.flowzati.archone.fulfillment.entrypoint.rest.response.CancellationProcessResponse;
import com.flowzati.archone.support.spring.orchestration.EnabledInEventsMode;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/orders/{orderId}/cancellation-requests")
@EnabledInEventsMode
public class CancellationProcessRest {
    private final GetCancellationProcessUsecase getCancellationProcess;
    private final VerifyOrderAccessUsecase verifyOrderAccessUsecase;
    private final CurrentUserAccess currentUserAccess;

    public CancellationProcessRest(
            GetCancellationProcessUsecase getCancellationProcess,
            VerifyOrderAccessUsecase verifyOrderAccessUsecase,
            CurrentUserAccess currentUserAccess) {
        this.getCancellationProcess = getCancellationProcess;
        this.verifyOrderAccessUsecase = verifyOrderAccessUsecase;
        this.currentUserAccess = currentUserAccess;
    }

    @GetMapping("/{requestId}")
    public ResponseEntity<CancellationProcessResponse> get(
            @PathVariable(name = "orderId") UUID orderId, @PathVariable(name = "requestId") UUID requestId) {
        verifyOrderAccessUsecase.verify(new VerifyOrderAccessCommand(orderId, currentUserAccess.accessibleOwners()));
        return getCancellationProcess
                .get(orderId, requestId)
                .map(CancellationProcessResponse::from)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
